package com.payflow.controller;

import com.payflow.dto.SessionUser;
import com.payflow.exception.HistoryExportLimitException;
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
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;

@Controller
public class HistoryController {

    /** The Unicode "byte order mark" character, code point FEFF. */
    private static final char BYTE_ORDER_MARK = (char) 0xFEFF;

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
        if (filter.applyDefaultsAndValidate(bindingResult)) {
            model.addAttribute("page", historyService.getHistoryPage(
                    user.getId(), filter.getFrom(), filter.getTo(), filter.getPage()));
            model.addAttribute("maxExportRows", HistoryService.MAX_EXPORT_ROWS);
        }
        return "history";
    }

    /** Downloads the filtered history or returns to the date filter if the result is too large. */
    @GetMapping("/history/export")
    public String exportCsv(@SessionAttribute(SessionUser.SESSION_KEY) SessionUser user,
                            @ModelAttribute("filter") HistoryFilter filter,
                            BindingResult bindingResult,
                            HttpServletResponse response,
                            RedirectAttributes redirectAttributes) throws IOException {
        if (!filter.applyDefaultsAndValidate(bindingResult)) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST, "Invalid date range");
            return null;
        }

        // Prepare the bounded export before setting any attachment headers.
        StringWriter csv = new StringWriter();
        try {
            historyService.writeCsv(user.getId(), filter.getFrom(), filter.getTo(), csv);
        } catch (HistoryExportLimitException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            redirectAttributes.addAttribute("from", filter.getFrom().toString());
            redirectAttributes.addAttribute("to", filter.getTo().toString());
            return "redirect:/history";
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
        writer.write(BYTE_ORDER_MARK);
        writer.write(csv.toString());
        writer.flush();
        return null;
    }
}
