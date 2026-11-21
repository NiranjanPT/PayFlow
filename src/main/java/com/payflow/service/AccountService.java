package com.payflow.service;

import com.payflow.dao.AccountDao;
import com.payflow.entity.Account;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class AccountService {

    private final AccountDao accountDao;

    public AccountService(AccountDao accountDao) {
        this.accountDao = accountDao;
    }

    /** Empty for the admin, who has no account. */
    @Transactional(readOnly = true)
    public Optional<Account> findAccountOfUser(Long userId) {
        return accountDao.findByUserId(userId);
    }
}
