package com.payflow.controller;

import com.payflow.dto.SessionUser;
import com.payflow.service.AccountService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.SessionAttribute;

@Controller
public class HomeController {

    private final AccountService accountService;

    public HomeController(AccountService accountService) {
        this.accountService = accountService;
    }

    @GetMapping("/")
    public String root() {
        return "redirect:/dashboard";
    }

    /**
     * Simple landing page for now; Phase 4 turns it into the full dashboard.
     * The AuthInterceptor guarantees the session attribute exists here.
     */
    @GetMapping("/dashboard")
    public String dashboard(@SessionAttribute(SessionUser.SESSION_KEY) SessionUser user, Model model) {
        accountService.findAccountOfUser(user.getId())
                .ifPresent(account -> model.addAttribute("account", account));
        return "dashboard";
    }
}
