package com.payflow.service;

import com.payflow.dao.AccountDao;
import com.payflow.dao.TransactionDao;
import com.payflow.entity.Account;
import com.payflow.entity.Role;
import com.payflow.entity.Transaction;
import com.payflow.entity.TransactionStatus;
import com.payflow.entity.User;
import com.payflow.exception.DailyLimitExceededException;
import com.payflow.exception.InsufficientBalanceException;
import com.payflow.exception.InvalidAmountException;
import com.payflow.exception.InvalidPinException;
import com.payflow.exception.PayeeNotFoundException;
import com.payflow.exception.SelfTransferException;
import com.payflow.form.TransferForm;
import com.payflow.security.CredentialAttemptLimiter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.InOrder;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * UNIT tests: no Spring, no database. Every collaborator is a Mockito mock,
 * so each test checks only TransferService's own rules, in milliseconds.
 *
 * (Without Spring there is no real transaction and no rollback here; that is
 * what TransferIntegrationTest checks on H2.)
 */
@ExtendWith(MockitoExtension.class)
class TransferServiceTest {

    private static final Long SENDER_USER_ID = 1L;
    private static final String CORRECT_PIN = "1234";

    @Mock
    private AccountDao accountDao;
    @Mock
    private TransactionDao transactionDao;
    @Mock
    private TransactionLogService transactionLogService;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private PlatformTransactionManager transactionManager;

    private TransferService transferService;
    private Account sender;
    private Account payee;

    @BeforeEach
    void setUp() {
        // Build the service by hand, passing in the mocks (constructor injection pays off here)
        transferService = new TransferService(accountDao, transactionDao, transactionLogService,
                new ReferenceIdGenerator(), passwordEncoder, new CredentialAttemptLimiter(), transactionManager);
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());

        User alice = new User("alice", "Alice", "alice@example.com", "pw-hash", "pin-hash", Role.USER);
        User bob = new User("bob", "Bob", "bob@example.com", "pw-hash", "pin-hash", Role.USER);
        sender = new Account(alice, "alice@payflow", new BigDecimal("10000.00"));
        payee = new Account(bob, "bob@payflow", new BigDecimal("500.00"));

        // Every test starts by loading the sender's account
        when(accountDao.findByUserId(SENDER_USER_ID)).thenReturn(Optional.of(sender));
    }

    @Test
    void successfulTransferMovesMoneyAndSavesASuccessRecord() {
        payeeExists();
        pinIsCorrect();
        alreadySentToday("0");

        Transaction result = transferService.transfer(SENDER_USER_ID, form("bob@payflow", "2500.00", CORRECT_PIN));

        assertBalances("7500.00", "3000.00");
        assertEquals(TransactionStatus.SUCCESS, result.getStatus());
        assertSame(sender, result.getFromAccount());
        assertSame(payee, result.getToAccount());
        assertTrue(result.getReferenceId().startsWith("PF"));

        ArgumentCaptor<Transaction> saved = ArgumentCaptor.forClass(Transaction.class);
        verify(transactionDao).save(saved.capture());
        assertSame(result, saved.getValue());
        verify(accountDao).flush(); // balance UPDATEs sent before the INSERT
        verify(transactionLogService, never()).recordFailure(any(), any(), any(), any(), any());
    }

    @Test
    void insufficientBalanceChangesNothingAndRecordsAFailure() {
        payeeExists();
        pinIsCorrect();

        assertThrows(InsufficientBalanceException.class,
                () -> transferService.transfer(SENDER_USER_ID, form("bob@payflow", "15000.00", CORRECT_PIN)));

        assertNothingChanged();
        verify(transactionLogService).recordFailure(any(), any(), eq(new BigDecimal("15000.00")),
                any(), contains("Insufficient balance"));
    }

    @Test
    void wrongPinIsRejected() {
        payeeExists();
        when(passwordEncoder.matches("9999", "pin-hash")).thenReturn(false);

        assertThrows(InvalidPinException.class,
                () -> transferService.transfer(SENDER_USER_ID, form("bob@payflow", "100.00", "9999")));

        assertNothingChanged();
        InOrder order = inOrder(transactionManager, transactionLogService);
        order.verify(transactionManager).rollback(any());
        order.verify(transactionLogService).recordFailure(any(), any(), any(), any(), eq("Incorrect transaction PIN"));
    }

    @Test
    void dailyLimitIsEnforced() {
        payeeExists();
        pinIsCorrect();
        alreadySentToday("20000.00"); // 20,000 + 6,000 > 25,000

        DailyLimitExceededException e = assertThrows(DailyLimitExceededException.class,
                () -> transferService.transfer(SENDER_USER_ID, form("bob@payflow", "6000.00", CORRECT_PIN)));

        assertTrue(e.getMessage().contains("5000.00 more today"), e.getMessage());
        assertNothingChanged();
        verify(transactionLogService).recordFailure(any(), any(), any(), any(), contains("Daily limit"));
    }

    @Test
    void cannotSendToYourself() {
        // Mixed case and spaces are normalised, so this is still alice@payflow
        when(accountDao.findByVpa("alice@payflow")).thenReturn(Optional.of(sender));
        pinIsCorrect();

        assertThrows(SelfTransferException.class,
                () -> transferService.transfer(SENDER_USER_ID, form("  Alice@PayFlow ", "100.00", CORRECT_PIN)));

        assertEquals(0, new BigDecimal("10000.00").compareTo(sender.getBalance()));
        verify(transactionDao, never()).save(any());
        verify(transactionLogService).recordFailure(any(), any(), any(), any(), contains("your own VPA"));
    }

    @Test
    void unknownPayeeIsRejected() {
        when(accountDao.findByVpa("ghost@payflow")).thenReturn(Optional.empty());
        pinIsCorrect();

        PayeeNotFoundException e = assertThrows(PayeeNotFoundException.class,
                () -> transferService.transfer(SENDER_USER_ID, form("ghost@payflow", "100.00", CORRECT_PIN)));

        assertTrue(e.getMessage().contains("ghost@payflow"));
        assertEquals(0, new BigDecimal("10000.00").compareTo(sender.getBalance()));
        verify(transactionDao, never()).save(any());
        // No payee account exists, so the FAILED record has no "to" account (null)
        verify(transactionLogService).recordFailure(any(), eq(null), any(), any(), contains("ghost@payflow"));
    }

    @Test
    void zeroOrNegativeAmountIsRejected() {
        payeeExists();

        assertThrows(InvalidAmountException.class,
                () -> transferService.transfer(SENDER_USER_ID, form("bob@payflow", "-50", CORRECT_PIN)));

        assertNothingChanged();
    }

    // ---------- helpers ----------

    private void payeeExists() {
        when(accountDao.findByVpa("bob@payflow")).thenReturn(Optional.of(payee));
    }

    private void pinIsCorrect() {
        when(passwordEncoder.matches(CORRECT_PIN, "pin-hash")).thenReturn(true);
    }

    private void alreadySentToday(String amount) {
        when(transactionDao.sumSentByUserSince(eq(SENDER_USER_ID), any(LocalDateTime.class)))
                .thenReturn(new BigDecimal(amount));
    }

    private void assertBalances(String expectedSender, String expectedPayee) {
        assertEquals(0, new BigDecimal(expectedSender).compareTo(sender.getBalance()), "sender balance");
        assertEquals(0, new BigDecimal(expectedPayee).compareTo(payee.getBalance()), "payee balance");
    }

    /** The "verify nothing changed" check for every failed transfer. */
    private void assertNothingChanged() {
        assertBalances("10000.00", "500.00");
        verify(accountDao, never()).flush();
        verify(transactionDao, never()).save(any());
    }

    private TransferForm form(String payeeVpa, String amount, String pin) {
        TransferForm form = new TransferForm();
        form.setPayeeVpa(payeeVpa);
        form.setAmount(new BigDecimal(amount));
        form.setRemark("test");
        form.setPin(pin);
        return form;
    }
}
