package com.payflow.controller;

import com.payflow.service.DatabaseInfoService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class HomeController {

    private final DatabaseInfoService databaseInfoService;

    // Constructor injection: Spring passes in the service bean from the root context.
    public HomeController(DatabaseInfoService databaseInfoService) {
        this.databaseInfoService = databaseInfoService;
    }

    @GetMapping("/")
    public String home(Model model) {
        model.addAttribute("database", databaseInfoService.describeDatabase());
        return "home"; // logical view name -> /WEB-INF/views/home.jsp
    }
}
