package com.payflow.controller;

import com.payflow.config.RootConfig;
import com.payflow.config.WebConfig;
import com.payflow.dto.SessionUser;
import com.payflow.form.RegistrationForm;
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
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.context.WebApplicationContext;

import javax.sql.DataSource;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * The transfer page through the real DispatcherServlet, including
 * GlobalExceptionHandler. Not @Transactional, because a failed transfer
 * commits its FAILED record in a separate transaction (see TransferIntegrationTest).
 */
@SpringJUnitWebConfig(classes = { RootConfig.class, WebConfig.class })
class TransferControllerTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserService userService;

    @Autowired
    private DataSource dataSource;

    private MockMvc mockMvc;
    private MockHttpSession aliceSession;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
        register("alice");
        register("bob");
        // Log alice in by putting her badge in a session, as AuthController would
        SessionUser alice = userService.login("alice", "password123").orElseThrow();
        aliceSession = new MockHttpSession();
        aliceSession.setAttribute(SessionUser.SESSION_KEY, alice);
    }

    @AfterEach
    void cleanUp() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.update("DELETE FROM transactions");
        jdbc.update("DELETE FROM accounts");
        jdbc.update("DELETE FROM users");
    }

    @Test
    void transferPageShowsTheSendersAccount() throws Exception {
        MvcResult result = mockMvc.perform(get("/transfer").session(aliceSession)).andReturn();

        assertEquals(200, result.getResponse().getStatus());
        assertEquals("transfer", result.getModelAndView().getViewName());
        assertTrue(result.getModelAndView().getModel().containsKey("account"));
    }

    @Test
    void badInputShowsFieldErrorsIncludingOurTypeMismatchMessage() throws Exception {
        MvcResult result = mockMvc.perform(post("/transfer").session(aliceSession)
                        .param("payeeVpa", "")
                        .param("amount", "abc")   // not a number
                        .param("pin", "12"))
                .andReturn();

        assertEquals("transfer", result.getModelAndView().getViewName());
        BindingResult errors = (BindingResult) result.getModelAndView().getModel()
                .get(BindingResult.MODEL_KEY_PREFIX + "transferForm");
        assertTrue(errors.hasFieldErrors("payeeVpa"));
        assertTrue(errors.hasFieldErrors("pin"));

        // "abc" could not become a BigDecimal: Spring's code is "typeMismatch",
        // and messages.properties turns it into a friendly sentence.
        FieldError amountError = errors.getFieldError("amount");
        assertEquals("typeMismatch", amountError.getCode());
        assertEquals("Enter a valid amount, for example 250 or 99.50",
                context.getMessage(amountError, Locale.ENGLISH));
    }

    @Test
    void brokenRuleIsTurnedIntoAFlashMessageByTheControllerAdvice() throws Exception {
        MvcResult result = mockMvc.perform(post("/transfer").session(aliceSession)
                        .param("payeeVpa", "bob@payflow")
                        .param("amount", "100")
                        .param("pin", "9999"))  // wrong PIN
                .andReturn();

        assertEquals("/transfer", result.getResponse().getRedirectedUrl());
        String error = (String) result.getFlashMap().get("error");
        assertEquals("Payment failed: Incorrect transaction PIN", error);
    }

    @Test
    void successfulTransferRedirectsWithTheReference() throws Exception {
        MvcResult result = mockMvc.perform(post("/transfer").session(aliceSession)
                        .param("payeeVpa", "bob@payflow")
                        .param("amount", "250.50")
                        .param("remark", "Dinner")
                        .param("pin", "1234"))
                .andReturn();

        assertEquals("/transfer", result.getResponse().getRedirectedUrl());
        String success = (String) result.getFlashMap().get("success");
        assertTrue(success.startsWith("Sent ₹250.50 to bob@payflow. Reference: PF"), success);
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
