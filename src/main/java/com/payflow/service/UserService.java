package com.payflow.service;

import com.payflow.dao.AccountDao;
import com.payflow.dao.UserDao;
import com.payflow.dto.SessionUser;
import com.payflow.entity.Account;
import com.payflow.entity.Role;
import com.payflow.entity.User;
import com.payflow.exception.RegistrationException;
import com.payflow.form.RegistrationForm;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Optional;

@Service
public class UserService {

    public static final BigDecimal OPENING_BALANCE = new BigDecimal("10000.00");
    public static final String VPA_SUFFIX = "@payflow";

    private final UserDao userDao;
    private final AccountDao accountDao;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserDao userDao, AccountDao accountDao, PasswordEncoder passwordEncoder) {
        this.userDao = userDao;
        this.accountDao = accountDao;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * Creates the user AND their account in ONE transaction: if saving the
     * account fails, the user insert is rolled back too, so we never end up
     * with a user who has no account.
     */
    @Transactional
    public Account register(RegistrationForm form) {
        String username = form.getUsername().trim().toLowerCase(Locale.ROOT);
        String email = form.getEmail().trim().toLowerCase(Locale.ROOT);

        if (userDao.existsByUsername(username)) {
            throw new RegistrationException("username", "This username is already taken");
        }
        if (userDao.existsByEmail(email)) {
            throw new RegistrationException("email", "An account with this email already exists");
        }

        // BCrypt adds a random salt, so the same password gives a different hash every time.
        User user = new User(username, form.getFullName().trim(), email,
                passwordEncoder.encode(form.getPassword()),
                passwordEncoder.encode(form.getPin()),
                Role.USER);
        userDao.save(user);

        Account account = new Account(user, username + VPA_SUFFIX, OPENING_BALANCE);
        accountDao.save(account);
        return account;
    }

    /**
     * Returns the logged-in user's badge, or empty if the username or password
     * is wrong. We don't say which one was wrong.
     */
    @Transactional(readOnly = true)
    public Optional<SessionUser> login(String username, String rawPassword) {
        String normalized = username.trim().toLowerCase(Locale.ROOT);
        return userDao.findByUsername(normalized)
                .filter(user -> passwordEncoder.matches(rawPassword, user.getPasswordHash()))
                .map(SessionUser::from);
    }
}
