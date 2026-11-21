package com.payflow.service;

import com.payflow.config.RootConfig;
import com.payflow.config.WebConfig;
import com.payflow.dto.PageResult;
import com.payflow.dto.TransactionView;
import com.payflow.entity.Account;
import com.payflow.entity.TransactionStatus;
import com.payflow.exception.TransferException;
import com.payflow.form.RegistrationForm;
import com.payflow.form.TransferForm;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;

import javax.sql.DataSource;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * History queries on H2 with real, committed transfers (including FAILED ones,
 * which are written by REQUIRES_NEW), so this class is not @Transactional.
 */
@SpringJUnitWebConfig(classes = { RootConfig.class, WebConfig.class })
class HistoryServiceTest {

    @Autowired
    private UserService userService;
    @Autowired
    private TransferService transferService;
    @Autowired
    private HistoryService historyService;
    @Autowired
    private DataSource dataSource;

    private JdbcTemplate jdbc;
    private Long aliceId;
    private Long bobId;
    private Long carolId;
    private final LocalDate today = LocalDate.now();

    @BeforeEach
    void setUp() {
        jdbc = new JdbcTemplate(dataSource);
        aliceId = register("alice");
        bobId = register("bob");
        carolId = register("carol");
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM transactions");
        jdbc.update("DELETE FROM accounts");
        jdbc.update("DELETE FROM users");
    }

    @Test
    void historyShowsSentAndReceivedButNotOtherPeoplesFailedAttempts() {
        send(aliceId, "bob@payflow", "100.00", "1234");                       // alice SENT
        send(bobId, "alice@payflow", "40.00", "1234");                        // alice RECEIVED
        assertThrows(TransferException.class,
                () -> send(aliceId, "ghost@payflow", "5.00", "1234"));        // alice's own FAILED attempt
        assertThrows(TransferException.class,
                () -> send(carolId, "alice@payflow", "5.00", "0000"));        // carol's FAILED attempt to alice

        PageResult<TransactionView> page = historyService.getHistoryPage(aliceId, today, today, 0);

        assertEquals(3, page.getTotalElements());
        List<TransactionView> rows = page.getContent();
        // Newest first
        assertEquals(TransactionStatus.FAILED, rows.get(0).getStatus());
        assertTrue(rows.get(0).getFailureReason().contains("ghost@payflow"));
        assertEquals(null, rows.get(0).getToVpa());                          // LEFT JOIN kept this row
        assertEquals("bob@payflow", rows.get(1).getFromVpa());               // received
        assertTrue(rows.get(2).isSentFrom("alice@payflow"));                 // sent
        // carol's failed attempt is in carol's history, not alice's
        assertEquals(1, historyService.getHistoryPage(carolId, today, today, 0).getTotalElements());
    }

    @Test
    void dateFilterUsesInclusiveDays() {
        send(aliceId, "bob@payflow", "10.00", "1234");
        send(aliceId, "bob@payflow", "20.00", "1234");
        // Move the second transfer to 40 days ago, late in the evening
        LocalDateTime longAgo = today.minusDays(40).atTime(23, 59, 30);
        jdbc.update("UPDATE transactions SET created_at = ? WHERE amount = 20.00", longAgo);

        assertEquals(1, historyService.getHistoryPage(aliceId, today.minusDays(29), today, 0).getTotalElements());
        // A range that ENDS on that day must still include 23:59:30 of it
        assertEquals(1, historyService.getHistoryPage(aliceId, today.minusDays(40), today.minusDays(40), 0)
                .getTotalElements());
        assertEquals(2, historyService.getHistoryPage(aliceId, today.minusDays(60), today, 0).getTotalElements());
    }

    @Test
    void historyIsPaged() {
        for (int i = 1; i <= 12; i++) {
            send(aliceId, "bob@payflow", "1.00", "1234");
        }

        PageResult<TransactionView> first = historyService.getHistoryPage(aliceId, today, today, 0);
        PageResult<TransactionView> second = historyService.getHistoryPage(aliceId, today, today, 1);
        PageResult<TransactionView> tooFar = historyService.getHistoryPage(aliceId, today, today, 99);

        assertEquals(10, first.getContent().size());
        assertEquals(2, first.getTotalPages());
        assertTrue(first.isFirst());
        assertEquals(2, second.getContent().size());
        assertTrue(second.isLast());
        assertEquals(1, tooFar.getNumber()); // clamped to the last page
    }

    @Test
    void dashboardShowsOnlyTheLastFive() {
        for (int i = 1; i <= 7; i++) {
            send(aliceId, "bob@payflow", i + ".00", "1234");
        }

        List<TransactionView> recent = historyService.getRecent(aliceId);

        assertEquals(5, recent.size());
        assertEquals(0, new BigDecimal("7.00").compareTo(recent.get(0).getAmount())); // newest first
    }

    @Test
    void csvContainsHeaderAndEscapedRows() throws Exception {
        TransferForm form = form("bob@payflow", "99.50", "1234");
        form.setRemark("=cmd, \"quoted\"");
        transferService.transfer(aliceId, form);

        StringWriter csv = new StringWriter();
        historyService.writeCsv(aliceId, today, today, csv);

        String[] lines = csv.toString().split("\r\n");
        assertEquals("Date,Reference ID,Type,From VPA,To VPA,Amount,Status,Remark,Failure reason", lines[0]);
        assertEquals(2, lines.length);
        assertTrue(lines[1].contains(",SENT,alice@payflow,bob@payflow,99.50,SUCCESS,\"'=cmd, \"\"quoted\"\"\","),
                lines[1]);
    }

    // ---------- helpers ----------

    private void send(Long userId, String payeeVpa, String amount, String pin) {
        transferService.transfer(userId, form(payeeVpa, amount, pin));
    }

    private TransferForm form(String payeeVpa, String amount, String pin) {
        TransferForm form = new TransferForm();
        form.setPayeeVpa(payeeVpa);
        form.setAmount(new BigDecimal(amount));
        form.setPin(pin);
        return form;
    }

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
}
