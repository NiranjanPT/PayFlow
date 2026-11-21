package com.payflow.controller;

import com.payflow.config.RootConfig;
import com.payflow.config.WebConfig;
import com.payflow.dto.DailyTotal;
import com.payflow.dto.PageResult;
import com.payflow.dto.SessionUser;
import com.payflow.dto.TransactionView;
import com.payflow.entity.Role;
import com.payflow.exception.TransferException;
import com.payflow.form.RegistrationForm;
import com.payflow.form.TransferForm;
import com.payflow.service.TransferService;
import com.payflow.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringJUnitWebConfig(classes = { RootConfig.class, WebConfig.class })
class AdminControllerTest {

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private UserService userService;
    @Autowired
    private TransferService transferService;
    @Autowired
    private DataSource dataSource;

    private JdbcTemplate jdbc;
    private MockMvc mockMvc;
    private MockHttpSession adminSession;
    private MockHttpSession aliceSession;

    @BeforeEach
    void setUp() {
        jdbc = new JdbcTemplate(dataSource);
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();

        register("alice");
        register("bob");
        SessionUser alice = userService.login("alice", "password123").orElseThrow();
        aliceSession = sessionFor(alice);
        // The interceptors only look at the session badge, so an admin badge is enough here
        adminSession = sessionFor(new SessionUser(999L, "admin", "PayFlow Admin", Role.ADMIN));

        Long bobId = userService.login("bob", "password123").orElseThrow().getId();
        send(alice.getId(), "bob@payflow", "300.00", "1234");
        send(alice.getId(), "bob@payflow", "200.00", "1234");
        send(bobId, "alice@payflow", "50.00", "1234");
        assertThrows(TransferException.class, () -> send(bobId, "alice@payflow", "10.00", "0000")); // FAILED
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM transactions");
        jdbc.update("DELETE FROM accounts");
        jdbc.update("DELETE FROM users");
    }

    @Test
    void normalUserGetsA403Page() throws Exception {
        MvcResult result = mockMvc.perform(get("/admin/transactions").session(aliceSession)).andReturn();

        assertEquals(403, result.getResponse().getStatus());
        assertEquals("error", result.getModelAndView().getViewName());
    }

    @Test
    void visitorWhoIsNotLoggedInIsSentToLoginFirst() throws Exception {
        MvcResult result = mockMvc.perform(get("/admin/transactions")).andReturn();

        assertEquals("/login", result.getResponse().getRedirectedUrl()); // AuthInterceptor runs first
    }

    @Test
    void adminSeesEveryUsersTransactionsIncludingFailedOnes() throws Exception {
        MvcResult result = mockMvc.perform(get("/admin/transactions").session(adminSession)).andReturn();

        assertEquals(200, result.getResponse().getStatus());
        PageResult<?> page = (PageResult<?>) result.getModelAndView().getModel().get("page");
        assertEquals(4, page.getTotalElements()); // 3 successful + 1 failed, from both users
    }

    @Test
    void adminCanFlagAndUnflagAndFilterByFlag() throws Exception {
        Long id = jdbc.queryForObject("SELECT id FROM transactions WHERE amount = 300.00", Long.class);
        String today = LocalDate.now().toString();

        MvcResult flagged = mockMvc.perform(post("/admin/transactions/" + id + "/flag").session(adminSession)
                        .param("flagged", "true")
                        .param("from", today).param("to", today).param("page", "0"))
                .andReturn();

        // Back to the list with the same filter in the URL, plus a flash message
        assertEquals("/admin/transactions?from=" + today + "&to=" + today + "&flaggedOnly=false&page=0",
                flagged.getResponse().getRedirectedUrl());
        assertTrue(((String) flagged.getFlashMap().get("success")).contains("flagged as suspicious"));
        assertEquals(Boolean.TRUE, jdbc.queryForObject("SELECT flagged FROM transactions WHERE id = ?", Boolean.class, id));

        // "Flagged only" now finds exactly that one
        MvcResult onlyFlagged = mockMvc.perform(get("/admin/transactions").session(adminSession)
                .param("flaggedOnly", "true")).andReturn();
        PageResult<?> page = (PageResult<?>) onlyFlagged.getModelAndView().getModel().get("page");
        assertEquals(1, page.getTotalElements());
        assertEquals(id, ((TransactionView) page.getContent().get(0)).getId());

        // Unflag
        mockMvc.perform(post("/admin/transactions/" + id + "/flag").session(adminSession).param("flagged", "false"));
        assertEquals(Boolean.FALSE, jdbc.queryForObject("SELECT flagged FROM transactions WHERE id = ?", Boolean.class, id));
    }

    @Test
    void flaggingAnUnknownTransactionGivesA404Page() throws Exception {
        MvcResult result = mockMvc.perform(post("/admin/transactions/999999/flag").session(adminSession)
                .param("flagged", "true")).andReturn();

        assertEquals(404, result.getResponse().getStatus());
        assertEquals("error", result.getModelAndView().getViewName());
    }

    @Test
    @SuppressWarnings("unchecked")
    void dailyTotalsGroupSuccessfulTransfersByDay() throws Exception {
        // Move the 200.00 transfer to 3 days ago, so we get two groups
        LocalDate threeDaysAgo = LocalDate.now().minusDays(3);
        jdbc.update("UPDATE transactions SET created_at = ? WHERE amount = 200.00", threeDaysAgo.atTime(10, 0));

        MvcResult result = mockMvc.perform(get("/admin/daily-totals").session(adminSession)).andReturn();

        Map<String, Object> model = result.getModelAndView().getModel();
        List<DailyTotal> totals = (List<DailyTotal>) model.get("totals");
        assertEquals(2, totals.size());
        // Newest day first: today = 300 + 50 (the FAILED 10.00 is not counted)
        assertEquals(LocalDate.now(), totals.get(0).getDay());
        assertEquals(2L, totals.get(0).getTransferCount());
        assertEquals(0, new BigDecimal("350.00").compareTo(totals.get(0).getTotalAmount()));
        assertEquals(threeDaysAgo, totals.get(1).getDay());
        assertEquals(0, new BigDecimal("200.00").compareTo(totals.get(1).getTotalAmount()));
        assertEquals(0, new BigDecimal("550.00").compareTo((BigDecimal) model.get("grandTotal")));
    }

    // ---------- helpers ----------

    private MockHttpSession sessionFor(SessionUser user) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(SessionUser.SESSION_KEY, user);
        return session;
    }

    private void send(Long userId, String payeeVpa, String amount, String pin) {
        TransferForm form = new TransferForm();
        form.setPayeeVpa(payeeVpa);
        form.setAmount(new BigDecimal(amount));
        form.setPin(pin);
        transferService.transfer(userId, form);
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
