package com.payflow.dao;

import com.payflow.dto.DailyTotal;
import com.payflow.dto.TransactionView;
import com.payflow.entity.Transaction;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface TransactionDao {

    void save(Transaction transaction);

    Optional<Transaction> findSuccessfulByRequestKey(Long senderAccountId, String requestKey);

    /** Total of this user's SUCCESSFUL outgoing transfers since the given time. */
    BigDecimal sumSentByUserSince(Long userId, LocalDateTime since);

    /**
     * One account's statement lines, newest first: everything it sent
     * (including failed attempts) and every successful payment it received.
     *
     * @param from   inclusive lower bound, or null for "no lower bound"
     * @param to     EXCLUSIVE upper bound, or null for "no upper bound"
     * @param offset rows to skip (page number x page size)
     * @param limit  maximum rows to return (page size)
     */
    List<TransactionView> findHistory(Long accountId, LocalDateTime from, LocalDateTime to, int offset, int limit);

    /** How many rows findHistory would return without paging. */
    long countHistory(Long accountId, LocalDateTime from, LocalDateTime to);

    // ---------- admin ----------

    Optional<Transaction> findById(Long id);

    /** Every transaction of every user in [from, to), newest first. */
    List<TransactionView> findAll(LocalDateTime from, LocalDateTime to, boolean flaggedOnly, int offset, int limit);

    long countAll(LocalDateTime from, LocalDateTime to, boolean flaggedOnly);

    /** Number and total of SUCCESSFUL transfers per calendar day in [from, to), newest day first. */
    List<DailyTotal> dailyTotals(LocalDateTime from, LocalDateTime to);
}
