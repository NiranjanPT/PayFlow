package com.payflow.controller;

import com.payflow.config.RootConfig;
import com.payflow.config.WebConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.ModelAndView;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * Loads the REAL configuration (both contexts) against H2 and sends a fake
 * GET / through DispatcherServlet. If any wiring is wrong, this fails.
 */
@SpringJUnitWebConfig(classes = { RootConfig.class, WebConfig.class })
class HomeControllerTest {

    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void homePageShowsConnectedDatabase() throws Exception {
        MvcResult result = mockMvc.perform(get("/")).andReturn();

        assertEquals(200, result.getResponse().getStatus());
        // The view resolver turned "home" into the JSP path
        assertEquals("/WEB-INF/views/home.jsp", result.getResponse().getForwardedUrl());

        ModelAndView modelAndView = result.getModelAndView();
        assertEquals("home", modelAndView.getViewName());
        // Tests use H2, so the page reports H2 instead of MySQL
        String database = (String) modelAndView.getModel().get("database");
        assertTrue(database.startsWith("H2"), "Expected H2 but got: " + database);
    }
}
