package com.payflow.dao;

import com.payflow.entity.Account;

import java.util.Optional;

public interface AccountDao {

    void save(Account account);

    Optional<Account> findById(Long id);

    Optional<Account> findByVpa(String vpa);

    Optional<Account> findByUserId(Long userId);

    /** Sends pending changes (the balance UPDATEs) to the database now, not at commit. */
    void flush();
}
