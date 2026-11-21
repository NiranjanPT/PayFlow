package com.payflow.controller;

import com.payflow.dto.DailyTotal;
import com.payflow.form.AdminTransactionFilter;
import com.payflow.form.HistoryFilter;
import com.payflow.service.AdminService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.util.List;

/**
 * Admin pages. @RequestMapping("/admin") on the class is a prefix for every
 * method, so "/transactions" below means "/admin/transactions". All of these
 * URLs are protected by AdminInterceptor.
 */
@Controller
@RequestMapping("/admin")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    /** /admin/transactions?from=...&to=...&flaggedOnly=true&page=0 */
    @GetMapping("/transactions")
    public String transactions(@ModelAttribute("filter") AdminTransactionFilter filter,
                               BindingResult bindingResult,
                               Model model) {
        if (filter.applyDefaultsAndValidate(bindingResult)) {
            model.addAttribute("page", adminService.getTransactionsPage(
                    filter.getFrom(), filter.getTo(), filter.isFlaggedOnly(), filter.getPage()));
        }
        return "admin/transactions";
    }

    /**
     * POST /admin/transactions/42/flag  with flagged=true (or false to clear it).
     * The hidden filter fields in the form come back in "filter", so we can
     * send the admin back to the same page with the same filter.
     */
    @PostMapping("/transactions/{id}/flag")
    public String setFlagged(@PathVariable Long id,
                             @RequestParam boolean flagged,
                             @ModelAttribute("filter") AdminTransactionFilter filter,
                             RedirectAttributes redirectAttributes) {
        String referenceId = adminService.setFlagged(id, flagged);

        // addFlashAttribute: hidden in the session, shown once after the redirect
        redirectAttributes.addFlashAttribute("success",
                referenceId + (flagged ? " flagged as suspicious." : " is no longer flagged."));
        // addAttribute: becomes part of the redirect URL (?from=...&to=...&page=...)
        if (filter.getFrom() != null && filter.getTo() != null) {
            redirectAttributes.addAttribute("from", filter.getFrom().toString());
            redirectAttributes.addAttribute("to", filter.getTo().toString());
        }
        redirectAttributes.addAttribute("flaggedOnly", filter.isFlaggedOnly());
        redirectAttributes.addAttribute("page", filter.getPage());
        return "redirect:/admin/transactions";
    }

    /** /admin/daily-totals?from=...&to=... */
    @GetMapping("/daily-totals")
    public String dailyTotals(@ModelAttribute("filter") HistoryFilter filter,
                              BindingResult bindingResult,
                              Model model) {
        if (filter.applyDefaultsAndValidate(bindingResult)) {
            List<DailyTotal> totals = adminService.getDailyTotals(filter.getFrom(), filter.getTo());
            model.addAttribute("totals", totals);
            model.addAttribute("grandCount", totals.stream().mapToLong(DailyTotal::getTransferCount).sum());
            model.addAttribute("grandTotal", totals.stream()
                    .map(DailyTotal::getTotalAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add));
        }
        return "admin/daily-totals";
    }
}
