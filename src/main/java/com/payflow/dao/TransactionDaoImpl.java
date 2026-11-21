package com.payflow.dao;

import com.payflow.entity.Transaction;
import com.payflow.entity.TransactionStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Repository
public class TransactionDaoImpl implements TransactionDao {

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
}
