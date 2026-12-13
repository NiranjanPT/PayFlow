package com.payflow.controller;

import com.payflow.dto.SessionUser;
import com.payflow.entity.Account;
import com.payflow.entity.Transaction;
import com.payflow.form.TransferForm;
import com.payflow.service.AccountService;
import com.payflow.service.TransferService;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.SessionAttribute;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Optional;
import java.util.UUID;

/**
 * The "Send money" page.
 *
 * Note what is NOT here: no try/catch for failed transfers. Rule violations
 * (wrong PIN, low balance...) are exceptions that travel up to
 * GlobalExceptionHandler, which turns them into a flash message.
 */
@Controller
public class TransferController {

    private final TransferService transferService;
    private final AccountService accountService;

    public TransferController(TransferService transferService, AccountService accountService) {
        this.transferService = transferService;
        this.accountService = accountService;
    }

    @GetMapping("/transfer")
    public String showTransferForm(@SessionAttribute(SessionUser.SESSION_KEY) SessionUser user,
                                   Model model, RedirectAttributes redirectAttributes) {
        if (!addAccountToModel(user, model)) {
            return redirectWithoutAccount(redirectAttributes);
        }
        TransferForm form = new TransferForm();
        form.setRequestKey(UUID.randomUUID());
        model.addAttribute("transferForm", form);
        return "transfer";
    }

    @PostMapping("/transfer")
    public String transfer(@SessionAttribute(SessionUser.SESSION_KEY) SessionUser user,
                           @Valid @ModelAttribute("transferForm") TransferForm form,
                           BindingResult bindingResult,
                           Model model,
                           RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            if (bindingResult.hasFieldErrors("requestKey")) {
                redirectAttributes.addFlashAttribute("error",
                        "The payment request was missing or invalid. Please try again using this form.");
                return "redirect:/transfer";
            }
            if (!addAccountToModel(user, model)) {
                return redirectWithoutAccount(redirectAttributes);
            }
            return "transfer"; // same page, with field errors
        }

        Transaction transaction = transferService.transfer(user.getId(), form);

        redirectAttributes.addFlashAttribute("success",
                // setScale(2): show "1500" as "1500.00" (the form allows at most 2 decimals)
                "Sent ₹" + transaction.getAmount().setScale(2).toPlainString() + " to "
                        + transaction.getToAccount().getVpa()
                        + ". Reference: " + transaction.getReferenceId());
        return "redirect:/transfer";
    }

    private String redirectWithoutAccount(RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute("error", "You need a PayFlow account to send money.");
        return "redirect:/dashboard";
    }

    /** Puts the sender's account in the model; false for the admin, who has none. */
    private boolean addAccountToModel(SessionUser user, Model model) {
        Optional<Account> account = accountService.findAccountOfUser(user.getId());
        account.ifPresent(a -> {
            model.addAttribute("account", a);
            model.addAttribute("dailyLimit", TransferService.DAILY_LIMIT);
        });
        return account.isPresent();
    }
}
