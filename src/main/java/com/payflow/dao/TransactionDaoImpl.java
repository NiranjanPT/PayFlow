package com.payflow.dao;

import com.payflow.dto.DailyTotal;
import com.payflow.dto.TransactionView;
import com.payflow.entity.Transaction;
import com.payflow.entity.TransactionStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class TransactionDaoImpl implements TransactionDao {

    // "SELECT new ..." is a constructor expression: Hibernate calls the
    // TransactionView constructor once per row instead of building entities.
    private static final String SELECT_VIEW =
            "SELECT new com.payflow.dto.TransactionView("
                    + "t.id, t.referenceId, t.createdAt, f.vpa, p.vpa, t.amount, "
                    + "t.remark, t.status, t.failureReason, t.flagged)";

    // The FROM part shared by the list queries and their COUNT queries.
    //   JOIN      : every transaction has a sender account
    //   LEFT JOIN : a failed attempt to an unknown VPA has NO payee account; an
    //               inner JOIN would silently drop those rows
    private static final String FROM_WITH_ACCOUNTS =
            " FROM Transaction t"
                    + " JOIN t.fromAccount f"
                    + " LEFT JOIN t.toAccount p";

    // Which rows belong in one account's history: everything it sent (failed
    // attempts too), plus SUCCESSFUL payments it received. Someone else's failed
    // attempt to pay this account is that person's business, so it is not shown.
    private static final String HISTORY_OWNER =
            " WHERE (f.id = :accountId OR (p.id = :accountId AND t.status = :success))";

    // Newest first; id breaks ties between rows from the same instant, so the
    // order is stable and no row repeats or vanishes between pages.
    private static final String NEWEST_FIRST = " ORDER BY t.createdAt DESC, t.id DESC";

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public void save(Transaction transaction) {
        // With IDENTITY ids, Hibernate runs the INSERT immediately (it needs
        // MySQL to tell it the new id), not at commit time.
        entityManager.persist(transaction);
    }

    @Override
    public Optional<Transaction> findSuccessfulByRequestKey(Long senderAccountId, String requestKey) {
        return entityManager.createQuery(
                        "SELECT t FROM Transaction t JOIN FETCH t.toAccount "
                                + "WHERE t.fromAccount.id = :senderId AND t.requestKey = :requestKey "
                                + "AND t.status = :status", Transaction.class)
                .setParameter("senderId", senderAccountId)
                .setParameter("requestKey", requestKey)
                .setParameter("status", TransactionStatus.SUCCESS)
                .getResultList()
                .stream()
                .findFirst();
    }

    @Override
    public BigDecimal sumSentByUserSince(Long userId, LocalDateTime since) {
        // COALESCE turns "no rows" (SUM = NULL) into 0.
        // t.fromAccount.user.id walks the relationships: Hibernate adds the join.
        return entityManager.createQuery(
                        "SELECT COALESCE(SUM(t.amount), 0) FROM Transaction t "
                                + "WHERE t.fromAccount.user.id = :userId "
                                + "AND t.status = :status "
                                + "AND t.createdAt >= :since", BigDecimal.class)
                .setParameter("userId", userId)
                .setParameter("status", TransactionStatus.SUCCESS)
                .setParameter("since", since)
                .getSingleResult();
    }

    // ---------- one account's history ----------

    @Override
    public List<TransactionView> findHistory(Long accountId, LocalDateTime from, LocalDateTime to,
                                             int offset, int limit) {
        String jpql = SELECT_VIEW + FROM_WITH_ACCOUNTS + HISTORY_OWNER + dateConditions(from, to) + NEWEST_FIRST;
        TypedQuery<TransactionView> query = entityManager.createQuery(jpql, TransactionView.class);
        setHistoryParameters(query, accountId, from, to);
        // Becomes "LIMIT ? OFFSET ?" in MySQL: the database returns one page only.
        return query.setFirstResult(offset)
                .setMaxResults(limit)
                .getResultList();
    }

    @Override
    public long countHistory(Long accountId, LocalDateTime from, LocalDateTime to) {
        String jpql = "SELECT COUNT(t)" + FROM_WITH_ACCOUNTS + HISTORY_OWNER + dateConditions(from, to);
        TypedQuery<Long> query = entityManager.createQuery(jpql, Long.class);
        setHistoryParameters(query, accountId, from, to);
        return query.getSingleResult();
    }

    // ---------- admin ----------

    @Override
    public Optional<Transaction> findById(Long id) {
        return Optional.ofNullable(entityManager.find(Transaction.class, id));
    }

    @Override
    public List<TransactionView> findAll(LocalDateTime from, LocalDateTime to, boolean flaggedOnly,
                                         int offset, int limit) {
        String jpql = SELECT_VIEW + FROM_WITH_ACCOUNTS + allTransactionsConditions(flaggedOnly) + NEWEST_FIRST;
        return entityManager.createQuery(jpql, TransactionView.class)
                .setParameter("from", from)
                .setParameter("to", to)
                .setFirstResult(offset)
                .setMaxResults(limit)
                .getResultList();
    }

    @Override
    public long countAll(LocalDateTime from, LocalDateTime to, boolean flaggedOnly) {
        String jpql = "SELECT COUNT(t)" + FROM_WITH_ACCOUNTS + allTransactionsConditions(flaggedOnly);
        return entityManager.createQuery(jpql, Long.class)
                .setParameter("from", from)
                .setParameter("to", to)
                .getSingleResult();
    }

    @Override
    public List<DailyTotal> dailyTotals(LocalDateTime from, LocalDateTime to) {
        // GROUP BY collapses all rows of the same day into ONE result row;
        // COUNT and SUM are then calculated per group.
        // CAST(... AS LocalDate) cuts the time off (21 Nov 21:45 -> 21 Nov). It is
        // Hibernate's HQL syntax; MySQL receives "cast(created_at as date)".
        return entityManager.createQuery(
                        "SELECT new com.payflow.dto.DailyTotal("
                                + "CAST(t.createdAt AS LocalDate), COUNT(t), SUM(t.amount))"
                                + " FROM Transaction t"
                                + " WHERE t.status = :success"
                                + " AND t.createdAt >= :from AND t.createdAt < :to"
                                + " GROUP BY CAST(t.createdAt AS LocalDate)"
                                + " ORDER BY CAST(t.createdAt AS LocalDate) DESC", DailyTotal.class)
                .setParameter("success", TransactionStatus.SUCCESS)
                .setParameter("from", from)
                .setParameter("to", to)
                .getResultList();
    }

    // ---------- helpers ----------

    /**
     * Adds only the date bounds that were given (the dashboard gives none).
     * Safe from SQL injection: we only append FIXED text here; the dates
     * themselves always travel as parameters.
     */
    private static String dateConditions(LocalDateTime from, LocalDateTime to) {
        String conditions = "";
        if (from != null) {
            conditions += " AND t.createdAt >= :from";
        }
        if (to != null) {
            conditions += " AND t.createdAt < :to";
        }
        return conditions;
    }

    private static String allTransactionsConditions(boolean flaggedOnly) {
        return " WHERE t.createdAt >= :from AND t.createdAt < :to"
                + (flaggedOnly ? " AND t.flagged = true" : "");
    }

    private static void setHistoryParameters(TypedQuery<?> query, Long accountId,
                                             LocalDateTime from, LocalDateTime to) {
        query.setParameter("accountId", accountId);
        query.setParameter("success", TransactionStatus.SUCCESS);
        if (from != null) {
            query.setParameter("from", from);
        }
        if (to != null) {
            query.setParameter("to", to);
        }
    }
}
