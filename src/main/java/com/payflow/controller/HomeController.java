package com.payflow.controller;

import com.payflow.dto.SessionUser;
import com.payflow.service.AccountService;
import com.payflow.service.HistoryService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.SessionAttribute;

@Controller
public class HomeController {

    private final AccountService accountService;
    private final HistoryService historyService;

    public HomeController(AccountService accountService, HistoryService historyService) {
        this.accountService = accountService;
        this.historyService = historyService;
    }

    @GetMapping("/")
    public String root() {
        return "redirect:/dashboard";
    }

    /**
     * Balance, VPA and the last 5 transactions.
     * The AuthInterceptor guarantees the session attribute exists here.
     */
    @GetMapping("/dashboard")
    public String dashboard(@SessionAttribute(SessionUser.SESSION_KEY) SessionUser user, Model model) {
        if (user.isAdmin()) {
            return "redirect:/admin/transactions"; // the admin's home page; admins have no account
        }
        accountService.findAccountOfUser(user.getId())
                .ifPresent(account -> model.addAttribute("account", account));
        model.addAttribute("transactions", historyService.getRecent(user.getId()));
        return "dashboard";
    }
}
