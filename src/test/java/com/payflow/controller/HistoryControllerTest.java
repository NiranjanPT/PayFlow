package com.payflow.controller;

import com.payflow.PayFlowIntegrationTest;
import com.payflow.dto.PageResult;
import com.payflow.dto.SessionUser;
import com.payflow.form.HistoryFilter;
import com.payflow.form.RegistrationForm;
import com.payflow.form.TransferForm;
import com.payflow.service.HistoryService;
import com.payflow.service.TransferService;
import com.payflow.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.BindingResult;
import org.springframework.web.context.WebApplicationContext;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

@PayFlowIntegrationTest
class HistoryControllerTest {

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private UserService userService;
    @Autowired
    private TransferService transferService;
    @Autowired
    private DataSource dataSource;

    private MockMvc mockMvc;
    private MockHttpSession aliceSession;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
        register("alice");
        register("bob");
        SessionUser alice = userService.login("alice", "password123").orElseThrow();
        aliceSession = new MockHttpSession();
        aliceSession.setAttribute(SessionUser.SESSION_KEY, alice);

        TransferForm form = new TransferForm();
        form.setPayeeVpa("bob@payflow");
        form.setAmount(new BigDecimal("75.00"));
        form.setPin("1234");
        transferService.transfer(alice.getId(), form);
    }

    @AfterEach
    void cleanUp() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.update("DELETE FROM transactions");
        jdbc.update("DELETE FROM accounts");
        jdbc.update("DELETE FROM users");
    }

    @Test
    void withoutAFilterTheLast30DaysAreShown() throws Exception {
        MvcResult result = mockMvc.perform(get("/history").session(aliceSession)).andReturn();

        Map<String, Object> model = result.getModelAndView().getModel();
        HistoryFilter filter = (HistoryFilter) model.get("filter");
        assertEquals(LocalDate.now(), filter.getTo());
        assertEquals(LocalDate.now().minusDays(29), filter.getFrom());
        assertEquals(1, ((PageResult<?>) model.get("page")).getTotalElements());
    }

    @Test
    void fromAfterToIsAFieldError() throws Exception {
        MvcResult result = mockMvc.perform(get("/history").session(aliceSession)
                        .param("from", "2026-11-20")
                        .param("to", "2026-11-01"))
                .andReturn();

        Map<String, Object> model = result.getModelAndView().getModel();
        BindingResult errors = (BindingResult) model.get(BindingResult.MODEL_KEY_PREFIX + "filter");
        assertTrue(errors.hasFieldErrors("to"));
        assertNull(model.get("page")); // no query was run
    }

    @Test
    void csvExportIsADownloadWithTheFilteredRows() throws Exception {
        String today = LocalDate.now().toString();
        MvcResult result = mockMvc.perform(get("/history/export").session(aliceSession)
                        .param("from", today)
                        .param("to", today))
                .andReturn();

        MockHttpServletResponse response = result.getResponse();
        assertEquals(200, response.getStatus());
        assertTrue(response.getContentType().startsWith("text/csv"));
        assertEquals("attachment; filename=\"payflow-history-" + today + "-to-" + today + ".csv\"",
                response.getHeader("Content-Disposition"));

        String body = response.getContentAsString(StandardCharsets.UTF_8);
        assertEquals(0xFEFF, body.charAt(0), "file must start with the UTF-8 byte order mark");
        assertTrue(body.substring(1).startsWith("Date,Reference ID,Type"), body);
        assertTrue(body.contains(",SENT,alice@payflow,bob@payflow,75.00,SUCCESS,"), body);
    }

    @Test
    void csvExportsTheLimitAndRejectsLargerResultsBeforeStartingADownload() throws Exception {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        LocalDate today = LocalDate.now();
        Long aliceAccountId = jdbc.queryForObject("SELECT id FROM accounts WHERE vpa = 'alice@payflow'", Long.class);
        String insert = """
                INSERT INTO transactions (reference_id, from_account_id, amount, status, flagged, created_at)
                VALUES (?, ?, 1.00, 'FAILED', FALSE, ?)
                """;
        List<Object[]> rows = IntStream.range(0, HistoryService.MAX_EXPORT_ROWS)
                .mapToObj(index -> new Object[] {"PFEXP" + index, aliceAccountId, today.atStartOfDay()})
                .toList();
        jdbc.batchUpdate(insert, rows.subList(0, rows.size() - 1));

        MockHttpServletResponse complete = mockMvc.perform(get("/history/export").session(aliceSession)
                        .param("from", today.toString()).param("to", today.toString()))
                .andReturn().getResponse();
        assertEquals(200, complete.getStatus());
        assertEquals(1L + HistoryService.MAX_EXPORT_ROWS,
                complete.getContentAsString(StandardCharsets.UTF_8).lines().count());

        jdbc.update(insert, rows.getLast());

        MvcResult rejected = mockMvc.perform(get("/history/export").session(aliceSession)
                        .param("from", today.toString()).param("to", today.toString()))
                .andReturn();
        assertEquals(302, rejected.getResponse().getStatus());
        assertNull(rejected.getResponse().getHeader("Content-Disposition"));
        assertEquals("", rejected.getResponse().getContentAsString());
        assertTrue(rejected.getResponse().getRedirectedUrl().startsWith("/history?"));
        assertTrue(rejected.getResponse().getRedirectedUrl().contains("from=" + today));
        assertTrue(rejected.getResponse().getRedirectedUrl().contains("to=" + today));
        assertTrue(rejected.getFlashMap().get("error").toString().contains("Choose a shorter date range"));
    }

    @Test
    void csvExportRejectsAnInvalidDate() throws Exception {
        MvcResult result = mockMvc.perform(get("/history/export").session(aliceSession)
                        .param("from", "not-a-date"))
                .andReturn();

        assertEquals(400, result.getResponse().getStatus());
    }

    private void register(String username) {
        RegistrationForm form = new RegistrationForm();
        form.setUsername(username);
        form.setFullName("Test " + username);
        form.setEmail(username + "@example.com");
        form.setPassword("password123");
        form.setConfirmPassword("password123");
        form.setPin("1234");
        form.setConfirmPin("1234");
        userService.register(form);
    }
}
