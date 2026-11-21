package com.payflow.controller;

import com.payflow.config.RootConfig;
import com.payflow.config.WebConfig;
import com.payflow.dto.SessionUser;
import com.payflow.entity.Account;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.BindingResult;
import org.springframework.web.context.WebApplicationContext;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Sends fake HTTP requests through the real DispatcherServlet, interceptor,
 * validation, controllers and services (on H2). No Tomcat needed.
 */
@SpringJUnitWebConfig(classes = { RootConfig.class, WebConfig.class })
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

    // ---------- Register ----------

    @Test
    void invalidRegistrationShowsTheFormAgainWithErrors() throws Exception {
        MvcResult result = mockMvc.perform(post("/register")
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

    // ---------- Full flow: register -> login -> dashboard -> logout ----------

    @Test
    void registerThenLoginThenSeeDashboardThenLogout() throws Exception {
        // Register: Post/Redirect/Get with a flash message
        MvcResult registered = register("grace");
        assertEquals("/login", registered.getResponse().getRedirectedUrl());
        String success = (String) registered.getFlashMap().get("success");
        assertTrue(success.contains("grace@payflow"));

        // Login: session gets the badge
        MvcResult loggedIn = mockMvc.perform(post("/login")
                        .param("username", "grace")
                        .param("password", "password123"))
                .andReturn();
        assertEquals("/dashboard", loggedIn.getResponse().getRedirectedUrl());
        MockHttpSession session = (MockHttpSession) loggedIn.getRequest().getSession(false);
        SessionUser user = (SessionUser) session.getAttribute(SessionUser.SESSION_KEY);
        assertEquals("grace", user.getUsername());

        // Dashboard: the interceptor lets us through and the account is shown
        MvcResult dashboard = mockMvc.perform(get("/dashboard").session(session)).andReturn();
        assertEquals(200, dashboard.getResponse().getStatus());
        Account account = (Account) dashboard.getModelAndView().getModel().get("account");
        assertEquals("grace@payflow", account.getVpa());

        // Logout: session destroyed, protected pages are blocked again
        MvcResult loggedOut = mockMvc.perform(post("/logout").session(session)).andReturn();
        assertEquals("/login", loggedOut.getResponse().getRedirectedUrl());
        assertTrue(session.isInvalid());
    }

    @Test
    void wrongPasswordRedirectsBackToLoginWithAnError() throws Exception {
        register("heidi");

        MvcResult result = mockMvc.perform(post("/login")
                        .param("username", "heidi")
                        .param("password", "wrong-password"))
                .andReturn();

        assertEquals("/login", result.getResponse().getRedirectedUrl());
        assertNotNull(result.getFlashMap().get("error"));
        // A session may exist (flash messages live in it), but it has no badge
        HttpSession session = result.getRequest().getSession(false);
        assertTrue(session == null || session.getAttribute(SessionUser.SESSION_KEY) == null);
    }

    // ---------- helpers ----------

    private MvcResult register(String username) throws Exception {
        return mockMvc.perform(validRegistration(username, username + "@example.com")).andReturn();
    }

    private MockHttpServletRequestBuilder validRegistration(String username, String email) {
        return post("/register")
                .param("username", username)
                .param("fullName", "Test " + username)
                .param("email", email)
                .param("password", "password123")
                .param("confirmPassword", "password123")
                .param("pin", "1234")
                .param("confirmPin", "1234");
    }

    private BindingResult bindingResult(MvcResult result, String formName) {
        return (BindingResult) result.getModelAndView().getModel()
                .get(BindingResult.MODEL_KEY_PREFIX + formName);
    }
}
