package com.payflow.service;

import com.payflow.dao.AccountDao;
import com.payflow.dao.TransactionDao;
import com.payflow.entity.Account;
import com.payflow.entity.Transaction;
import com.payflow.entity.TransactionStatus;
import com.payflow.exception.DailyLimitExceededException;
import com.payflow.exception.InsufficientBalanceException;
import com.payflow.exception.InvalidAmountException;
import com.payflow.exception.InvalidPinException;
import com.payflow.exception.PayeeNotFoundException;
import com.payflow.exception.SelfTransferException;
import com.payflow.exception.TransferException;
import com.payflow.form.TransferForm;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Optional;

@Service
public class TransferService {

    public static final BigDecimal DAILY_LIMIT = new BigDecimal("25000.00");

    private final AccountDao accountDao;
    private final TransactionDao transactionDao;
    private final TransactionLogService transactionLogService;
    private final ReferenceIdGenerator referenceIdGenerator;
    private final PasswordEncoder passwordEncoder;

    public TransferService(AccountDao accountDao, TransactionDao transactionDao,
                           TransactionLogService transactionLogService,
                           ReferenceIdGenerator referenceIdGenerator, PasswordEncoder passwordEncoder) {
        this.accountDao = accountDao;
        this.transactionDao = transactionDao;
        this.transactionLogService = transactionLogService;
        this.referenceIdGenerator = referenceIdGenerator;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * Sends money from the logged-in user's account to the payee's VPA.
     *
     * ONE transaction covers the debit, the credit and the SUCCESS record:
     * Spring's proxy begins it before this method, commits after it returns,
     * and rolls ALL of it back if any exception escapes.
     *
     * @return the SUCCESS transaction (with its reference id)
     * @throws TransferException a business rule failed; a FAILED record was saved
     * @throws org.springframework.dao.OptimisticLockingFailureException another
     *         transfer changed one of the two accounts at the same moment; nothing
     *         was saved, and the user should simply retry
     */
    @Transactional
    public Transaction transfer(Long senderUserId, TransferForm form) {
        Account sender = accountDao.findByUserId(senderUserId)
                .orElseThrow(() -> new IllegalStateException("User " + senderUserId + " has no account"));

        String payeeVpa = normalise(form.getPayeeVpa());
        BigDecimal amount = form.getAmount();
        String remark = blankToNull(form.getRemark());
        Optional<Account> payee = accountDao.findByVpa(payeeVpa);

        try {
            // ---- 1. Check every rule BEFORE changing anything ----
            // (Up to here we have only READ. Reads take no row locks, which
            //  matters for recordFailure below; see the note in the catch block.)
            if (amount == null || amount.signum() <= 0) {
                throw new InvalidAmountException();
            }
            // sender.getUser() is a LAZY proxy; reading the PIN hash makes Hibernate
            // load the user now. That works because we are inside the transaction.
            if (!passwordEncoder.matches(form.getPin(), sender.getUser().getPinHash())) {
                throw new InvalidPinException();
            }
            if (payeeVpa.equals(sender.getVpa())) {
                throw new SelfTransferException();
            }
            if (payee.isEmpty()) {
                throw new PayeeNotFoundException(payeeVpa);
            }
            if (sender.getBalance().compareTo(amount) < 0) {
                throw new InsufficientBalanceException(sender.getBalance());
            }
            LocalDateTime startOfToday = LocalDate.now().atStartOfDay();
            BigDecimal sentToday = transactionDao.sumSentByUserSince(senderUserId, startOfToday);
            if (sentToday.add(amount).compareTo(DAILY_LIMIT) > 0) {
                throw new DailyLimitExceededException(DAILY_LIMIT, DAILY_LIMIT.subtract(sentToday).max(BigDecimal.ZERO));
            }
        } catch (TransferException e) {
            // Save the FAILED attempt in its OWN transaction (REQUIRES_NEW), then
            // rethrow so THIS transaction rolls back. This is safe only because no
            // rule check above has written anything yet: our paused transaction
            // holds no row locks that the new transaction could get stuck behind.
            transactionLogService.recordFailure(sender.getId(),
                    payee.map(Account::getId).orElse(null), amount, remark, e.getMessage());
            throw e;
        }

        // ---- 2. Move the money ----
        // No "save" call: sender and payee are MANAGED entities, so Hibernate
        // detects the changed balances ("dirty checking") and writes them.
        Account receiver = payee.get();
        sender.debit(amount);
        receiver.credit(amount);

        // Write the two balance UPDATEs NOW, before inserting the transaction row.
        // Each UPDATE runs "... WHERE id = ? AND version = ?". If another transfer
        // changed the account since we read it, 0 rows match and Hibernate throws
        // an optimistic locking exception here; the whole transaction rolls back.
        // Doing the UPDATEs first also means we lock the account rows before the
        // INSERT below needs them for its foreign-key check, avoiding a MySQL
        // deadlock between two concurrent transfers.
        accountDao.flush();

        // ---- 3. Record the success ----
        Transaction transaction = new Transaction(referenceIdGenerator.next(), sender, receiver,
                amount, remark, TransactionStatus.SUCCESS);
        transactionDao.save(transaction);
        return transaction;
    }

    private static String normalise(String vpa) {
        return vpa == null ? "" : vpa.trim().toLowerCase(Locale.ROOT);
    }

    private static String blankToNull(String text) {
        return (text == null || text.isBlank()) ? null : text.trim();
    }
}
