package com.payflow.service;

import com.payflow.config.RootConfig;
import com.payflow.config.WebConfig;
import com.payflow.entity.Account;
import com.payflow.exception.InsufficientBalanceException;
import com.payflow.exception.InvalidPinException;
import com.payflow.form.RegistrationForm;
import com.payflow.form.TransferForm;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.RepetitionInfo;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * INTEGRATION tests on H2 with real Spring transactions.
 *
 * Deliberately NOT @Transactional: these tests need real COMMITS (the
 * REQUIRES_NEW record, two threads each with their own transaction), so the
 * test cannot wrap everything in one rolled-back transaction. Instead,
 * cleanUp() empties the tables after each test.
 */
@SpringJUnitWebConfig(classes = { RootConfig.class, WebConfig.class })
class TransferIntegrationTest {

    @Autowired
    private UserService userService;

    @Autowired
    private TransferService transferService;

    @Autowired
    private DataSource dataSource;

    private JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        jdbc = new JdbcTemplate(dataSource);
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM transactions");
        jdbc.update("DELETE FROM accounts");
        jdbc.update("DELETE FROM users");
    }

    @Test
    void successfulTransferIsCommittedWithANewVersion() {
        Long aliceId = register("alice");
        register("bob");

        transferService.transfer(aliceId, form("bob@payflow", "2500.00", "1234"));

        assertEquals(0, new BigDecimal("7500.00").compareTo(balanceOf("alice@payflow")));
        assertEquals(0, new BigDecimal("12500.00").compareTo(balanceOf("bob@payflow")));
        // @Version went 0 -> 1 on both rows
        assertEquals(1L, jdbc.queryForObject("SELECT version FROM accounts WHERE vpa = 'alice@payflow'", Long.class));
        assertEquals(1, countTransactions("SUCCESS"));
    }

    @Test
    void failedAttemptIsSavedEvenThoughTheTransferRolledBack() {
        Long aliceId = register("alice");
        register("bob");

        assertThrows(InvalidPinException.class,
                () -> transferService.transfer(aliceId, form("bob@payflow", "100.00", "0000")));

        // The transfer's transaction rolled back: no money moved...
        assertEquals(0, new BigDecimal("10000.00").compareTo(balanceOf("alice@payflow")));
        assertEquals(0, new BigDecimal("10000.00").compareTo(balanceOf("bob@payflow")));
        assertEquals(0, countTransactions("SUCCESS"));
        // ...but the FAILED record, written with REQUIRES_NEW, was committed separately
        Map<String, Object> failed = jdbc.queryForMap(
                "SELECT status, failure_reason FROM transactions WHERE status = 'FAILED'");
        assertEquals("Incorrect transaction PIN", failed.get("failure_reason"));
    }

    /**
     * Two threads send 6,000 each from the same 10,000 account at the same
     * instant. Only one can succeed. Whichever way the race goes, the balance
     * must never go below zero and no money may appear or disappear.
     * Repeated 5 times because thread timing differs on every run.
     */
    @RepeatedTest(5)
    void concurrentTransfersFromOneAccountNeverOverdraw(RepetitionInfo repetition) throws Exception {
        String suffix = String.valueOf(repetition.getCurrentRepetition());
        Long payerId = register("payer" + suffix);
        register("first" + suffix);
        register("second" + suffix);

        CountDownLatch bothReady = new CountDownLatch(2);
        CountDownLatch startSignal = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<String>> results = new ArrayList<>();
            for (String payee : List.of("first" + suffix, "second" + suffix)) {
                Callable<String> task = () -> {
                    bothReady.countDown();
                    startSignal.await(); // both threads are released together
                    try {
                        transferService.transfer(payerId, form(payee + "@payflow", "6000.00", "1234"));
                        return "SUCCESS";
                    } catch (Exception e) {
                        return e.getClass().getSimpleName();
                    }
                };
                results.add(pool.submit(task));
            }
            bothReady.await();
            startSignal.countDown();

            List<String> outcomes = new ArrayList<>();
            for (Future<String> result : results) {
                outcomes.add(result.get(30, TimeUnit.SECONDS));
            }
            // Printed so you can see in the test output how each race went
            System.out.println("Concurrent transfer round " + suffix + ": " + outcomes);

            // Exactly one transfer went through
            assertEquals(1, outcomes.stream().filter("SUCCESS"::equals).count(), outcomes.toString());
            // The loser either hit the @Version check (a real collision) or, if it
            // started a moment later, saw the reduced balance.
            String loser = outcomes.stream().filter(o -> !o.equals("SUCCESS")).findFirst().orElseThrow();
            assertTrue(isConcurrencyFailure(loser) || loser.equals(InsufficientBalanceException.class.getSimpleName()),
                    "unexpected outcome: " + loser);
        } finally {
            pool.shutdownNow();
        }

        BigDecimal payerBalance = balanceOf("payer" + suffix + "@payflow");
        assertTrue(payerBalance.signum() >= 0, "balance went negative: " + payerBalance);
        assertEquals(0, new BigDecimal("4000.00").compareTo(payerBalance));
        // Money is conserved: 3 accounts x 10,000 = 30,000
        BigDecimal total = jdbc.queryForObject("SELECT SUM(balance) FROM accounts", BigDecimal.class);
        assertEquals(0, new BigDecimal("30000.00").compareTo(total));
    }

    // ---------- helpers ----------

    private boolean isConcurrencyFailure(String exceptionName) {
        // ObjectOptimisticLockingFailureException, CannotAcquireLockException, ... all
        // extend ConcurrencyFailureException; the name check keeps the test readable.
        return exceptionName.contains("OptimisticLocking") || exceptionName.contains("Lock")
                || exceptionName.equals(ConcurrencyFailureException.class.getSimpleName());
    }

    /** Registers a user (committed) and returns their user id. */
    private Long register(String username) {
        RegistrationForm form = new RegistrationForm();
        form.setUsername(username);
        form.setFullName("Test " + username);
        form.setEmail(username + "@example.com");
        form.setPassword("password123");
        form.setConfirmPassword("password123");
        form.setPin("1234");
        form.setConfirmPin("1234");
        Account account = userService.register(form);
        return account.getUser().getId();
    }

    private BigDecimal balanceOf(String vpa) {
        return jdbc.queryForObject("SELECT balance FROM accounts WHERE vpa = ?", BigDecimal.class, vpa);
    }

    private int countTransactions(String status) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM transactions WHERE status = ?", Integer.class, status);
    }

    private TransferForm form(String payeeVpa, String amount, String pin) {
        TransferForm form = new TransferForm();
        form.setPayeeVpa(payeeVpa);
        form.setAmount(new BigDecimal(amount));
        form.setPin(pin);
        return form;
    }
}
