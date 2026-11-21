package com.payflow.service;

import com.payflow.dao.AccountDao;
import com.payflow.dao.TransactionDao;
import com.payflow.entity.Account;
import com.payflow.entity.Transaction;
import com.payflow.entity.TransactionStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

/**
 * Writes the FAILED record for a transfer that broke a rule.
 *
 * Why a separate class? @Transactional works through a Spring proxy that
 * wraps the bean. If TransferService called its OWN method, the call would
 * not pass through the proxy and REQUIRES_NEW would be silently ignored.
 * Calling another bean goes through that bean's proxy, so it works.
 */
@Service
public class TransactionLogService {

    private final AccountDao accountDao;
    private final TransactionDao transactionDao;
    private final ReferenceIdGenerator referenceIdGenerator;

    public TransactionLogService(AccountDao accountDao, TransactionDao transactionDao,
                                 ReferenceIdGenerator referenceIdGenerator) {
        this.accountDao = accountDao;
        this.transactionDao = transactionDao;
        this.referenceIdGenerator = referenceIdGenerator;
    }

    /**
     * REQUIRES_NEW: pause the caller's transaction, run this method in a
     * brand-new one, and COMMIT it on return. When the caller's transfer then
     * rolls back, this record has already been committed, so it survives.
     *
     * We receive ids, not entities: the caller's entities belong to the
     * caller's (paused) persistence context, so we load our own copies.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailure(Long fromAccountId, Long toAccountId, BigDecimal amount,
                              String remark, String reason) {
        Account from = accountDao.findById(fromAccountId).orElseThrow();
        Account to = (toAccountId == null) ? null : accountDao.findById(toAccountId).orElse(null);

        Transaction failed = new Transaction(referenceIdGenerator.next(), from, to,
                amount == null ? BigDecimal.ZERO : amount, remark, TransactionStatus.FAILED);
        failed.setFailureReason(reason);
        transactionDao.save(failed);
    }
}
