package com.payflow.controller;

import com.payflow.config.RootConfig;
import com.payflow.config.WebConfig;
import com.payflow.dto.SessionUser;
import com.payflow.entity.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Every kind of error ends on the same friendly error page, with the correct
 * HTTP status code (not 200, and never a stack trace).
 */
@SpringJUnitWebConfig(classes = { RootConfig.class, WebConfig.class })
class ErrorHandlingTest {

    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;
    private MockHttpSession adminSession;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
        adminSession = new MockHttpSession();
        adminSession.setAttribute(SessionUser.SESSION_KEY, new SessionUser(1L, "admin", "Admin", Role.ADMIN));
    }

    @Test
    void unknownUrlGivesA404Page() throws Exception {
        assertErrorPage(mockMvc.perform(get("/no-such-page").session(adminSession)).andReturn(), 404);
    }

    @Test
    void wrongHttpMethodGivesA405Page() throws Exception {
        // /logout only accepts POST
        assertErrorPage(mockMvc.perform(get("/logout").session(adminSession)).andReturn(), 405);
    }

    @Test
    void nonNumericIdGivesA400Page() throws Exception {
        assertErrorPage(mockMvc.perform(post("/admin/transactions/abc/flag").session(adminSession)
                .param("flagged", "true")).andReturn(), 400);
    }

    @Test
    void missingRequiredParameterGivesA400Page() throws Exception {
        // "flagged" is a required @RequestParam
        assertErrorPage(mockMvc.perform(post("/admin/transactions/1/flag").session(adminSession)).andReturn(), 400);
    }

    private void assertErrorPage(MvcResult result, int expectedStatus) {
        assertEquals(expectedStatus, result.getResponse().getStatus());
        assertEquals("error", result.getModelAndView().getViewName());
        assertEquals(expectedStatus, result.getModelAndView().getModel().get("statusCode"));
    }
}
