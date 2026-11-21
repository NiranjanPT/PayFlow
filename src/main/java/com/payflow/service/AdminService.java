package com.payflow.service;

import com.payflow.dao.TransactionDao;
import com.payflow.dto.DailyTotal;
import com.payflow.dto.PageResult;
import com.payflow.dto.TransactionView;
import com.payflow.entity.Transaction;
import com.payflow.exception.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Administrator operations. Only reachable through /admin/** URLs, which
 * AdminInterceptor restricts to the ADMIN role.
 */
@Service
public class AdminService {

    public static final int PAGE_SIZE = 20;

    private final TransactionDao transactionDao;

    public AdminService(TransactionDao transactionDao) {
        this.transactionDao = transactionDao;
    }

    /** All users' transactions between two dates (both inclusive), one page at a time. */
    @Transactional(readOnly = true)
    public PageResult<TransactionView> getTransactionsPage(LocalDate from, LocalDate to,
                                                           boolean flaggedOnly, int page) {
        LocalDateTime start = from.atStartOfDay();
        LocalDateTime end = to.plusDays(1).atStartOfDay();

        long total = transactionDao.countAll(start, end, flaggedOnly);
        int totalPages = (int) ((total + PAGE_SIZE - 1) / PAGE_SIZE);
        int safePage = Math.max(0, Math.min(page, totalPages - 1));

        List<TransactionView> rows = transactionDao.findAll(start, end, flaggedOnly, safePage * PAGE_SIZE, PAGE_SIZE);
        return new PageResult<>(rows, safePage, PAGE_SIZE, total);
    }

    /**
     * Marks a transaction as suspicious (or clears the mark).
     * No save() call: the entity is managed, so dirty checking writes
     * "UPDATE transactions SET flagged = ? WHERE id = ?" at commit.
     *
     * @return the transaction's reference id, for the confirmation message
     */
    @Transactional
    public String setFlagged(Long transactionId, boolean flagged) {
        Transaction transaction = transactionDao.findById(transactionId)
                .orElseThrow(() -> new NotFoundException("Transaction " + transactionId + " does not exist."));
        transaction.setFlagged(flagged);
        return transaction.getReferenceId();
    }

    @Transactional(readOnly = true)
    public List<DailyTotal> getDailyTotals(LocalDate from, LocalDate to) {
        return transactionDao.dailyTotals(from.atStartOfDay(), to.plusDays(1).atStartOfDay());
    }
}
