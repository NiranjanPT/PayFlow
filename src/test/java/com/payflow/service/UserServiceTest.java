package com.payflow.service;

import com.payflow.config.RootConfig;
import com.payflow.config.WebConfig;
import com.payflow.dao.UserDao;
import com.payflow.dto.SessionUser;
import com.payflow.entity.Account;
import com.payflow.entity.Role;
import com.payflow.entity.User;
import com.payflow.exception.RegistrationException;
import com.payflow.form.RegistrationForm;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Integration test on H2: real service, real DAOs, real Hibernate.
 * Same configuration as the web tests, so Spring reuses one cached context.
 * @Transactional on a test class = every test is rolled back at the end,
 * so tests never see each other's data.
 */
@SpringJUnitWebConfig(classes = { RootConfig.class, WebConfig.class })
@Transactional
class UserServiceTest {

    @Autowired
    private UserService userService;

    @Autowired
    private AccountService accountService;

    @Autowired
    private UserDao userDao;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void registerCreatesUserWithHashedSecretsAndAnOpeningAccount() {
        Account account = userService.register(form("alice", "alice@example.com"));

        assertEquals("alice@payflow", account.getVpa());
        // compareTo, not equals: BigDecimal.equals also compares scale, so 10000 != 10000.00
        assertEquals(0, new BigDecimal("10000.00").compareTo(account.getBalance()));

        User user = userDao.findByUsername("alice").orElseThrow();
        assertEquals(Role.USER, user.getRole());
        assertNotEquals("password123", user.getPasswordHash());     // never stored as plain text
        assertTrue(passwordEncoder.matches("password123", user.getPasswordHash()));
        assertTrue(passwordEncoder.matches("1234", user.getPinHash()));
        assertTrue(accountService.findAccountOfUser(user.getId()).isPresent());
    }

    @Test
    void registerNormalisesUsernameAndEmailToLowercase() {
        Account account = userService.register(form("Bob", "Bob@Example.COM"));

        assertEquals("bob@payflow", account.getVpa());
        assertTrue(userDao.existsByEmail("bob@example.com"));
    }

    @Test
    void registerRejectsDuplicateUsername() {
        userService.register(form("carol", "carol@example.com"));

        RegistrationException e = assertThrows(RegistrationException.class,
                () -> userService.register(form("carol", "other@example.com")));
        assertEquals("username", e.getField());
    }

    @Test
    void registerRejectsDuplicateEmail() {
        userService.register(form("dave", "dave@example.com"));

        RegistrationException e = assertThrows(RegistrationException.class,
                () -> userService.register(form("dave2", "dave@example.com")));
        assertEquals("email", e.getField());
    }

    @Test
    void loginSucceedsOnlyWithTheCorrectPassword() {
        userService.register(form("erin", "erin@example.com"));

        Optional<SessionUser> ok = userService.login("erin", "password123");
        assertTrue(ok.isPresent());
        assertEquals("erin", ok.get().getUsername());

        assertTrue(userService.login("erin", "wrong-password").isEmpty());
        assertTrue(userService.login("nobody", "password123").isEmpty());
    }

    private RegistrationForm form(String username, String email) {
        RegistrationForm form = new RegistrationForm();
        form.setUsername(username);
        form.setFullName("Test " + username);
        form.setEmail(email);
        form.setPassword("password123");
        form.setConfirmPassword("password123");
        form.setPin("1234");
        form.setConfirmPin("1234");
        return form;
    }
}
