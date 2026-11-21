package com.payflow.controller;

import com.payflow.dto.SessionUser;
import com.payflow.form.HistoryFilter;
import com.payflow.service.AccountService;
import com.payflow.service.HistoryService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.SessionAttribute;

import java.io.IOException;
import java.io.PrintWriter;
import java.time.LocalDate;

@Controller
public class HistoryController {

    /** Without a filter, show the last 30 days (today included). */
    private static final int DEFAULT_DAYS = 30;

    private final HistoryService historyService;
    private final AccountService accountService;

    public HistoryController(HistoryService historyService, AccountService accountService) {
        this.historyService = historyService;
        this.accountService = accountService;
    }

    /** /history?from=2026-11-01&to=2026-11-21&page=0 */
    @GetMapping("/history")
    public String history(@SessionAttribute(SessionUser.SESSION_KEY) SessionUser user,
                          @ModelAttribute("filter") HistoryFilter filter,
                          BindingResult bindingResult,
                          Model model) {
        accountService.findAccountOfUser(user.getId())
                .ifPresent(account -> model.addAttribute("account", account));
        if (isValid(filter, bindingResult)) {
            model.addAttribute("page", historyService.getHistoryPage(
                    user.getId(), filter.getFrom(), filter.getTo(), filter.getPage()));
        }
        return "history";
    }

    /**
     * Same filter, but the whole result as a CSV file. The method writes the
     * response body itself, so it returns void: there is no view to render.
     */
    @GetMapping("/history/export")
    public void exportCsv(@SessionAttribute(SessionUser.SESSION_KEY) SessionUser user,
                          @ModelAttribute("filter") HistoryFilter filter,
                          BindingResult bindingResult,
                          HttpServletResponse response) throws IOException {
        if (!isValid(filter, bindingResult)) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST, "Invalid date range");
            return;
        }

        String fileName = "payflow-history-" + filter.getFrom() + "-to-" + filter.getTo() + ".csv";
        response.setContentType("text/csv");
        response.setCharacterEncoding("UTF-8");
        // "attachment" makes the browser download the file instead of showing it
        response.setHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"");
        // Bank statements should not be kept in shared caches
        response.setHeader("Cache-Control", "no-store");

        PrintWriter writer = response.getWriter();
        // Byte Order Mark: tells Excel the file is UTF-8, so ₹ and names like Zoë show correctly
        writer.write('﻿');
        historyService.writeCsv(user.getId(), filter.getFrom(), filter.getTo(), writer);
        writer.flush();
    }

    /** Fills in default dates, then checks the range. Errors go into bindingResult. */
    private boolean isValid(HistoryFilter filter, BindingResult bindingResult) {
        LocalDate today = LocalDate.now();
        if (filter.getTo() == null && !bindingResult.hasFieldErrors("to")) {
            filter.setTo(today);
        }
        if (filter.getFrom() == null && !bindingResult.hasFieldErrors("from")) {
            filter.setFrom(today.minusDays(DEFAULT_DAYS - 1));
        }
        if (bindingResult.hasErrors()) {
            return false; // e.g. "abc" typed as a date: typeMismatch
        }
        if (filter.getFrom().isAfter(filter.getTo())) {
            bindingResult.rejectValue("to", "range", "'To' must be on or after 'From'");
            return false;
        }
        return true;
    }
}
