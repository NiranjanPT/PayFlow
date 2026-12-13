package com.payflow.service;

import com.payflow.PayFlowIntegrationTest;
import com.payflow.dao.AccountDao;
import com.payflow.dao.UserDao;
import com.payflow.dto.SessionUser;
import com.payflow.entity.Account;
import com.payflow.entity.Role;
import com.payflow.entity.User;
import com.payflow.exception.RegistrationException;
import com.payflow.form.RegistrationForm;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;

/**
 * Integration test on H2: real service, real DAOs, real Hibernate.
 * Same configuration as the web tests, so Spring reuses one cached context.
 * @Transactional on a test class = every test is rolled back at the end,
 * so tests never see each other's data.
 */
@PayFlowIntegrationTest
@Transactional
class UserServiceTest {

    @Autowired
    private UserService userService;

    @Autowired
    private AccountService accountService;

    @Autowired
    private UserDao userDao;

    @Autowired
    private AccountDao accountDao;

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

    @ParameterizedTest
    @CsvSource({"carol, other@example.com, username", "carol2, carol@example.com, email"})
    void registerReportsDuplicatesEnforcedByTheDatabase(String username, String email, String field) {
        userService.register(form("carol", "carol@example.com"));
        UserDao staleDuplicateChecks = mock(UserDao.class, delegatesTo(userDao));
        doReturn(false).when(staleDuplicateChecks).existsByUsername(username);
        doReturn(false).when(staleDuplicateChecks).existsByEmail(email);
        UserService service = new UserService(staleDuplicateChecks, accountDao, passwordEncoder);

        RegistrationException e = assertThrows(RegistrationException.class, () -> service.register(form(username, email)));
        assertEquals(field, e.getField());
    }

    @Test
    void aMultibytePasswordAtTheBcryptByteLimitCanBeUsedToLogIn() {
        String password = "é".repeat(36);
        RegistrationForm registration = form("unicode", "unicode@example.com");
        registration.setPassword(password);
        userService.register(registration);

        assertTrue(userService.login("unicode", password).isPresent());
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
