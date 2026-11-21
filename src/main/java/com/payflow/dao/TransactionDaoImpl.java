package com.payflow.dao;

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

@Repository
public class TransactionDaoImpl implements TransactionDao {

    // The FROM part shared by the history query and its COUNT query.
    //   JOIN      : every transaction has a sender account
    //   LEFT JOIN : a failed attempt to an unknown VPA has NO payee account; an
    //               inner JOIN would silently drop those rows
    private static final String HISTORY_FROM =
            " FROM Transaction t"
                    + " JOIN t.fromAccount f"
                    + " LEFT JOIN t.toAccount p";

    // Which rows belong in one account's history: everything it sent (failed
    // attempts too), plus SUCCESSFUL payments it received. Someone else's failed
    // attempt to pay this account is that person's business, so it is not shown.
    private static final String HISTORY_OWNER =
            " WHERE (f.id = :accountId OR (p.id = :accountId AND t.status = :success))";

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public void save(Transaction transaction) {
        // With IDENTITY ids, Hibernate runs the INSERT immediately (it needs
        // MySQL to tell it the new id), not at commit time.
        entityManager.persist(transaction);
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

    @Override
    public List<TransactionView> findHistory(Long accountId, LocalDateTime from, LocalDateTime to,
                                             int offset, int limit) {
        // "SELECT new ..." is a constructor expression: Hibernate calls the
        // TransactionView constructor once per row instead of building entities.
        String jpql = "SELECT new com.payflow.dto.TransactionView("
                + "t.id, t.referenceId, t.createdAt, f.vpa, p.vpa, t.amount, "
                + "t.remark, t.status, t.failureReason, t.flagged)"
                + HISTORY_FROM + HISTORY_OWNER + dateConditions(from, to)
                + " ORDER BY t.createdAt DESC, t.id DESC";

        TypedQuery<TransactionView> query = entityManager.createQuery(jpql, TransactionView.class);
        setHistoryParameters(query, accountId, from, to);
        // Becomes "LIMIT ? OFFSET ?" in MySQL: the database returns one page only.
        return query.setFirstResult(offset)
                .setMaxResults(limit)
                .getResultList();
    }

    @Override
    public long countHistory(Long accountId, LocalDateTime from, LocalDateTime to) {
        String jpql = "SELECT COUNT(t)" + HISTORY_FROM + HISTORY_OWNER + dateConditions(from, to);
        TypedQuery<Long> query = entityManager.createQuery(jpql, Long.class);
        setHistoryParameters(query, accountId, from, to);
        return query.getSingleResult();
    }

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
