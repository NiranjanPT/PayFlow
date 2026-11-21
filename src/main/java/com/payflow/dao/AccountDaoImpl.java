package com.payflow.dao;

import com.payflow.entity.Account;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public class AccountDaoImpl implements AccountDao {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public void save(Account account) {
        entityManager.persist(account);
    }

    @Override
    public Optional<Account> findById(Long id) {
        return Optional.ofNullable(entityManager.find(Account.class, id));
    }

    @Override
    public Optional<Account> findByVpa(String vpa) {
        return entityManager
                .createQuery("SELECT a FROM Account a WHERE a.vpa = :vpa", Account.class)
                .setParameter("vpa", vpa)
                .getResultStream()
                .findFirst();
    }

    @Override
    public Optional<Account> findByUserId(Long userId) {
        // a.user.id reads the user_id column directly; no join, no user load.
        return entityManager
                .createQuery("SELECT a FROM Account a WHERE a.user.id = :userId ORDER BY a.id", Account.class)
                .setParameter("userId", userId)
                .setMaxResults(1)
                .getResultStream()
                .findFirst();
    }

    @Override
    public void flush() {
        entityManager.flush();
    }
}
