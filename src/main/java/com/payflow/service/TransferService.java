package com.payflow.service;

import com.payflow.dao.AccountDao;
import com.payflow.dao.TransactionDao;
import com.payflow.entity.Account;
import com.payflow.entity.Transaction;
import com.payflow.entity.TransactionStatus;
import com.payflow.exception.AccessDeniedException;
import com.payflow.exception.DailyLimitExceededException;
import com.payflow.exception.InsufficientBalanceException;
import com.payflow.exception.InvalidAmountException;
import com.payflow.exception.InvalidPinException;
import com.payflow.exception.PayeeNotFoundException;
import com.payflow.exception.PaymentRequestConflictException;
import com.payflow.exception.SelfTransferException;
import com.payflow.exception.TransferException;
import com.payflow.form.TransferForm;
import com.payflow.security.CredentialAttemptLimiter;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

@Service
public class TransferService {

    public static final BigDecimal DAILY_LIMIT = new BigDecimal("25000.00");

    private static final Logger LOG = Logger.getLogger(TransferService.class.getName());

    private final AccountDao accountDao;
    private final TransactionDao transactionDao;
    private final TransactionLogService transactionLogService;
    private final ReferenceIdGenerator referenceIdGenerator;
    private final PasswordEncoder passwordEncoder;
    private final CredentialAttemptLimiter attemptLimiter;
    private final TransactionTemplate transactions;

    public TransferService(AccountDao accountDao, TransactionDao transactionDao,
                           TransactionLogService transactionLogService,
                           ReferenceIdGenerator referenceIdGenerator, PasswordEncoder passwordEncoder,
                           CredentialAttemptLimiter attemptLimiter, PlatformTransactionManager transactionManager) {
        this.accountDao = accountDao;
        this.transactionDao = transactionDao;
        this.transactionLogService = transactionLogService;
        this.referenceIdGenerator = referenceIdGenerator;
        this.passwordEncoder = passwordEncoder;
        this.attemptLimiter = attemptLimiter;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    /**
     * Sends money from the logged-in user's account to the payee's VPA.
     * This method owns the transaction boundary so the payment finishes before
     * an audit write or a fresh lookup for a concurrent duplicate can begin.
     */
    @Transactional(propagation = Propagation.NEVER)
    public Transaction transfer(Long senderUserId, TransferForm form) {
        String requestKey = form.getRequestKey() == null ? null : form.getRequestKey().toString();
        Payment payment = new Payment(requestKey, normalise(form.getPayeeVpa()), form.getAmount(),
                blankToNull(form.getRemark()));
        String pin = form.getPin();
        try {
            return transferOrReplay(senderUserId, payment, pin);
        } catch (DeclinedTransfer declined) {
            try {
                transactionLogService.recordFailure(declined.senderId, declined.receiverId, payment.amount(),
                        payment.remark(), declined.reason.getMessage());
            } catch (RuntimeException auditFailure) {
                LOG.log(Level.WARNING, "Could not record a payment rejection for account " + declined.senderId,
                        auditFailure);
            }
            throw declined.reason;
        }
    }

    private Transaction transferOrReplay(Long senderUserId, Payment payment, String pin) {
        try {
            return transactions.execute(status -> executePayment(senderUserId, payment, pin, null));
        } catch (ConcurrencyFailureException | DataIntegrityViolationException writeFailure) {
            if (payment.requestKey() == null) {
                throw writeFailure;
            }
            // A duplicate may have won an account version check or inserted
            // the unique key first. Read again after rolling back our writes.
            return transactions.execute(status -> executePayment(senderUserId, payment, pin, writeFailure));
        }
    }

    private Transaction executePayment(Long senderUserId, Payment payment, String pin, RuntimeException writeFailure) {
        Account sender = accountDao.findByUserId(senderUserId)
                .orElseThrow(() -> new AccessDeniedException("You need a PayFlow account to send money."));
        Optional<Transaction> previous = payment.requestKey() == null ? Optional.empty()
                : transactionDao.findSuccessfulByRequestKey(sender.getId(), payment.requestKey());
        if (writeFailure != null && previous.isEmpty()) {
            throw writeFailure;
        }

        Account receiver = accountDao.findByVpa(payment.payeeVpa()).orElse(null);
        BigDecimal amount = payment.amount();
        LocalDateTime paymentTime = LocalDateTime.now();
        try {
            if (amount == null || amount.signum() <= 0) {
                throw new InvalidAmountException();
            }
            if (!attemptLimiter.verifyPin(senderUserId, () -> passwordEncoder.matches(pin, sender.getUser().getPinHash()))) {
                throw new InvalidPinException();
            }
            if (previous.isPresent()) {
                return replay(previous.get(), receiver, payment);
            }
            if (receiver == null) {
                throw new PayeeNotFoundException(payment.payeeVpa());
            }
            if (receiver == sender || (sender.getId() != null && sender.getId().equals(receiver.getId()))) {
                throw new SelfTransferException();
            }
            if (sender.getBalance().compareTo(amount) < 0) {
                throw new InsufficientBalanceException(sender.getBalance());
            }
            LocalDateTime startOfToday = paymentTime.toLocalDate().atStartOfDay();
            BigDecimal sentToday = transactionDao.sumSentByUserSince(senderUserId, startOfToday);
            if (sentToday.add(amount).compareTo(DAILY_LIMIT) > 0) {
                throw new DailyLimitExceededException(DAILY_LIMIT, DAILY_LIMIT.subtract(sentToday).max(BigDecimal.ZERO));
            }
        } catch (TransferException e) {
            throw new DeclinedTransfer(sender.getId(), receiver == null ? null : receiver.getId(), e);
        }

        // ---- 2. Move the money ----
        // No "save" call: sender and payee are MANAGED entities, so Hibernate
        // detects the changed balances ("dirty checking") and writes them.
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
                amount, payment.remark(), TransactionStatus.SUCCESS);
        transaction.setRequestKey(payment.requestKey());
        transaction.setCreatedAt(paymentTime);
        transactionDao.save(transaction);
        return transaction;
    }

    private static Transaction replay(Transaction previous, Account receiver, Payment payment) {
        if (receiver == null || !previous.getToAccount().getId().equals(receiver.getId())
                || previous.getAmount().compareTo(payment.amount()) != 0
                || !Objects.equals(previous.getRemark(), payment.remark())) {
            throw new PaymentRequestConflictException();
        }
        return previous;
    }

    private static String normalise(String vpa) {
        return vpa == null ? "" : vpa.trim().toLowerCase(Locale.ROOT);
    }

    private static String blankToNull(String text) {
        return (text == null || text.isBlank()) ? null : text.trim();
    }

    private record Payment(String requestKey, String payeeVpa, BigDecimal amount, String remark) {
    }

    private static final class DeclinedTransfer extends RuntimeException {

        private final Long senderId;
        private final Long receiverId;
        private final TransferException reason;

        private DeclinedTransfer(Long senderId, Long receiverId, TransferException reason) {
            super(reason);
            this.senderId = senderId;
            this.receiverId = receiverId;
            this.reason = reason;
        }
    }
}
