package com.payflow.controller;

import com.payflow.exception.TransferException;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * ONE place that turns exceptions from any controller into a user-friendly
 * response. Controllers stay free of try/catch blocks.
 *
 * Every handler follows Post/Redirect/Get: put a flash message, redirect.
 */
@ControllerAdvice
public class GlobalExceptionHandler {

    /**
     * Any broken transfer rule: InsufficientBalanceException, InvalidPinException,
     * DailyLimitExceededException, PayeeNotFoundException (and the others that
     * extend TransferException). Their messages are already user-friendly.
     */
    @ExceptionHandler(TransferException.class)
    public String handleTransferRuleBroken(TransferException ex, RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute("error", "Payment failed: " + ex.getMessage());
        return "redirect:/transfer";
    }

    /**
     * Two transfers touched the same account at the same moment.
     * Covers OptimisticLockingFailureException (our @Version check) and, on
     * MySQL, a deadlock or lock timeout. The whole transfer was rolled back,
     * so it is safe to just try again.
     */
    @ExceptionHandler(ConcurrencyFailureException.class)
    public String handleConcurrentUpdate(RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute("error",
                "Another payment on this account was being processed at the same moment. "
                        + "No money was moved. Please try again.");
        return "redirect:/transfer";
    }
}
