package com.payflow.controller;

import com.payflow.PayFlowIntegrationTest;
import com.payflow.dto.SessionUser;
import com.payflow.entity.Account;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.BindingResult;
import org.springframework.web.context.WebApplicationContext;

import static com.payflow.support.CsrfRequests.withCsrf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Sends fake HTTP requests through the real DispatcherServlet, interceptor,
 * validation, controllers and services (on H2). No Tomcat needed.
 */
@PayFlowIntegrationTest
@Transactional
class AuthControllerTest {

    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    // ---------- Interceptor ----------

    @Test
    void protectedPageRedirectsToLoginWhenNotLoggedIn() throws Exception {
        MvcResult result = mockMvc.perform(get("/dashboard")).andReturn();

        assertEquals(302, result.getResponse().getStatus());
        assertEquals("/login", result.getResponse().getRedirectedUrl());
    }

    @Test
    void loginRegisterAndStaticFilesAreOpenWithoutLogin() throws Exception {
        assertEquals(200, mockMvc.perform(get("/login")).andReturn().getResponse().getStatus());
        assertEquals(200, mockMvc.perform(get("/register")).andReturn().getResponse().getStatus());
        assertEquals(200, mockMvc.perform(get("/static/css/payflow.css")).andReturn().getResponse().getStatus());
    }

    @Test
    void formTokenMustBelongToTheSubmittingSession() throws Exception {
        MockHttpSession registerSession = (MockHttpSession) mockMvc.perform(get("/register"))
                .andReturn().getRequest().getSession(false);
        MockHttpSession loginSession = (MockHttpSession) mockMvc.perform(get("/login"))
                .andReturn().getRequest().getSession(false);
        String otherToken = (String) loginSession.getAttribute("payflowCsrfToken");
        assertNotNull(otherToken);

        // Rejected before the controller runs: back to a fresh form, nothing registered
        MvcResult missing = mockMvc.perform(post("/register").session(registerSession)).andReturn();
        assertEquals("/register", missing.getResponse().getRedirectedUrl());
        assertNotNull(missing.getFlashMap().get("error"));
        MvcResult mismatched = mockMvc.perform(post("/register").session(registerSession)
                .param("_csrf", otherToken)).andReturn();
        assertEquals("/register", mismatched.getResponse().getRedirectedUrl());
        assertNotNull(mismatched.getFlashMap().get("error"));
    }

    @Test
    void loginFormFromAnEndedSessionShowsAFreshLoginPageInsteadOf403() throws Exception {
        register("ivan");

        // No session: e.g. the login page stayed open while the server restarted
        MvcResult result = mockMvc.perform(post("/login")
                        .param("_csrf", "token-from-an-old-session")
                        .param("username", "ivan")
                        .param("password", "password123"))
                .andReturn();

        assertEquals("/login", result.getResponse().getRedirectedUrl());
        assertEquals("This form expired. Please try again.", result.getFlashMap().get("error"));
        HttpSession session = result.getRequest().getSession(false);
        assertTrue(session == null || session.getAttribute(SessionUser.SESSION_KEY) == null);
    }

    // ---------- Register ----------

    @Test
    void invalidRegistrationShowsTheFormAgainWithErrors() throws Exception {
        MvcResult result = mockMvc.perform(post("/register")
                        .with(withCsrf())
                        .param("username", "A!")          // uppercase + symbol + too short
                        .param("fullName", "")
                        .param("email", "not-an-email")
                        .param("password", "password123")
                        .param("confirmPassword", "different")
                        .param("pin", "12")
                        .param("confirmPin", "12"))
                .andReturn();

        assertEquals(200, result.getResponse().getStatus()); // no redirect: same page
        assertEquals("register", result.getModelAndView().getViewName());

        BindingResult errors = bindingResult(result, "registrationForm");
        assertTrue(errors.hasFieldErrors("username"));
        assertTrue(errors.hasFieldErrors("fullName"));
        assertTrue(errors.hasFieldErrors("email"));
        assertTrue(errors.hasFieldErrors("confirmPassword"));
        assertTrue(errors.hasFieldErrors("pin"));
    }

    @Test
    void duplicateUsernameIsShownNextToTheUsernameField() throws Exception {
        register("frank");

        MvcResult result = mockMvc.perform(validRegistration("frank", "frank2@example.com")).andReturn();

        assertEquals("register", result.getModelAndView().getViewName());
        assertTrue(bindingResult(result, "registrationForm").hasFieldErrors("username"));
    }

    @Test
    void aMultibytePasswordOverTheBcryptByteLimitIsAFieldError() throws Exception {
        String password = "é".repeat(37);
        MvcResult result = mockMvc.perform(post("/register")
                        .with(withCsrf())
                        .param("username", "unicode")
                        .param("fullName", "Test Unicode")
                        .param("email", "unicode@example.com")
                        .param("password", password)
                        .param("confirmPassword", password)
                        .param("pin", "1234")
                        .param("confirmPin", "1234"))
                .andReturn();

        assertEquals(200, result.getResponse().getStatus());
        assertEquals("register", result.getModelAndView().getViewName());
        assertTrue(bindingResult(result, "registrationForm").hasFieldErrors("password"));
    }

    // ---------- Full flow: register -> login -> dashboard -> logout ----------

    @Test
    void registerThenLoginThenSeeDashboardThenLogout() throws Exception {
        // Register: Post/Redirect/Get with a flash message
        MvcResult registered = register("grace");
        assertEquals("/login", registered.getResponse().getRedirectedUrl());
        String success = (String) registered.getFlashMap().get("success");
        assertTrue(success.contains("grace@payflow"));

        // Login: session gets the badge
        MockHttpSession loginSession = (MockHttpSession) mockMvc.perform(get("/login"))
                .andReturn().getRequest().getSession(false);
        String formToken = (String) loginSession.getAttribute("payflowCsrfToken");
        assertNotNull(formToken);
        MvcResult loggedIn = mockMvc.perform(post("/login").session(loginSession)
                        .param("_csrf", formToken)
                        .param("username", "grace")
                        .param("password", "password123"))
                .andReturn();
        assertEquals("/dashboard", loggedIn.getResponse().getRedirectedUrl());
        MockHttpSession session = (MockHttpSession) loggedIn.getRequest().getSession(false);
        SessionUser user = (SessionUser) session.getAttribute(SessionUser.SESSION_KEY);
        assertEquals("grace", user.getUsername());
        // The token handed out before login is replaced at login
        String tokenAfterLogin = (String) session.getAttribute("payflowCsrfToken");
        assertNotNull(tokenAfterLogin);
        assertNotEquals(formToken, tokenAfterLogin);

        // Dashboard: the interceptor lets us through and the account is shown
        MvcResult dashboard = mockMvc.perform(get("/dashboard").session(session)).andReturn();
        assertEquals(200, dashboard.getResponse().getStatus());
        Account account = (Account) dashboard.getModelAndView().getModel().get("account");
        assertEquals("grace@payflow", account.getVpa());

        // Logout: session destroyed, protected pages are blocked again
        MvcResult loggedOut = mockMvc.perform(post("/logout").session(session).with(withCsrf())).andReturn();
        assertEquals("/login", loggedOut.getResponse().getRedirectedUrl());
        assertTrue(session.isInvalid());
    }

    @Test
    void wrongPasswordRedirectsBackToLoginWithAnError() throws Exception {
        register("heidi");

        MvcResult result = mockMvc.perform(post("/login")
                        .with(withCsrf())
                        .param("username", "heidi")
                        .param("password", "wrong-password"))
                .andReturn();

        assertEquals("/login", result.getResponse().getRedirectedUrl());
        assertNotNull(result.getFlashMap().get("error"));
        // A session may exist (flash messages live in it), but it has no badge
        HttpSession session = result.getRequest().getSession(false);
        assertTrue(session == null || session.getAttribute(SessionUser.SESSION_KEY) == null);
    }

    @Test
    void tooManyFailedLoginsReturn429WithRetryAfter() throws Exception {
        for (int attempt = 0; attempt < 10; attempt++) {
            assertEquals(302, loginFromRateLimitedAddress().getResponse().getStatus());
        }
        MvcResult result = loginFromRateLimitedAddress();
        assertEquals(429, result.getResponse().getStatus());
        assertEquals("error", result.getModelAndView().getViewName());
        long retryAfter = Long.parseLong(result.getResponse().getHeader(HttpHeaders.RETRY_AFTER));
        assertTrue(retryAfter > 0 && retryAfter <= 300);
    }

    // ---------- helpers ----------

    private MvcResult register(String username) throws Exception {
        return mockMvc.perform(validRegistration(username, username + "@example.com")).andReturn();
    }

    private MockHttpServletRequestBuilder validRegistration(String username, String email) {
        return post("/register")
                .with(withCsrf())
                .param("username", username)
                .param("fullName", "Test " + username)
                .param("email", email)
                .param("password", "password123")
                .param("confirmPassword", "password123")
                .param("pin", "1234")
                .param("confirmPin", "1234");
    }

    private MvcResult loginFromRateLimitedAddress() throws Exception {
        return mockMvc.perform(post("/login").with(withCsrf()).with(request -> {
                    request.setRemoteAddr("192.0.2.10");
                    return request;
                }).param("username", "unknownuser").param("password", "wrong-password"))
                .andReturn();
    }

    private BindingResult bindingResult(MvcResult result, String formName) {
        return (BindingResult) result.getModelAndView().getModel()
                .get(BindingResult.MODEL_KEY_PREFIX + formName);
    }
}
