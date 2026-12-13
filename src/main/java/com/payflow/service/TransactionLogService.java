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
 * TransferService calls this after the rejected payment transaction has rolled
 * back and released its connection. The audit record commits independently.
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
     * The transfer's entities belonged to its persistence context, so this
     * transaction loads its own copies by ID.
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
