package com.payflow.controller;

import com.payflow.exception.AccessDeniedException;
import com.payflow.exception.InvalidCsrfTokenException;
import com.payflow.exception.NotFoundException;
import com.payflow.exception.TooManyAttemptsException;
import com.payflow.exception.TransferException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * ONE place that turns exceptions from any controller (or interceptor) into a
 * user-friendly response. Controllers stay free of try/catch blocks.
 *
 * Spring picks the handler whose exception type is the CLOSEST match, so the
 * catch-all Exception handler at the bottom is only used when nothing more
 * specific fits.
 *
 *   TransferException             -> flash message, back to the transfer form
 *   ConcurrencyFailureException   -> flash "please try again", back to the form
 *   InvalidCsrfTokenException     -> flash "form expired", back to a fresh form
 *   AccessDeniedException         -> 403 error page
 *   NotFoundException             -> 404 error page
 *   anything else                 -> its own status (404, 405, 400) or 500
 */
@ControllerAdvice
public class GlobalExceptionHandler {

    // java.util.logging is built into the JDK; Tomcat writes it to its console and log files
    private static final Logger LOG = Logger.getLogger(GlobalExceptionHandler.class.getName());

    // ---------- money transfer problems: Post/Redirect/Get with a flash message ----------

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

    /**
     * A form came back without this session's CSRF token, usually because the
     * page was opened before a logout, timeout or server restart. The request
     * was not processed; show a fresh form (with a fresh token) instead of a
     * dead-end 403 page.
     */
    @ExceptionHandler(InvalidCsrfTokenException.class)
    public String handleInvalidCsrfToken(InvalidCsrfTokenException ex, RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute("error", ex.getMessage());
        return "redirect:" + ex.getRedirectPath();
    }

    // ---------- everything else: an error page with the right HTTP status ----------

    @ExceptionHandler(AccessDeniedException.class)
    public ModelAndView handleAccessDenied(AccessDeniedException ex) {
        return errorPage(HttpStatus.FORBIDDEN, "Access denied", ex.getMessage());
    }

    @ExceptionHandler(NotFoundException.class)
    public ModelAndView handleNotFound(NotFoundException ex) {
        return errorPage(HttpStatus.NOT_FOUND, "Not found", ex.getMessage());
    }

    @ExceptionHandler(TooManyAttemptsException.class)
    public ModelAndView handleTooManyAttempts(TooManyAttemptsException ex, HttpServletResponse response) {
        response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(ex.getRetryAfterSeconds()));
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        return errorPage(HttpStatus.TOO_MANY_REQUESTS, "Please wait before trying again", ex.getMessage());
    }

    /**
     * The safety net.
     * - Spring's own web exceptions (unknown URL, wrong HTTP method, missing
     *   parameter...) implement ErrorResponse and already know their status.
     * - TypeMismatchException: e.g. /admin/transactions/abc/flag, where "abc" is not a number.
     * - Anything else is a bug: log every detail for developers, but show the
     *   user only a calm message, never a stack trace (it reveals internals).
     */
    @ExceptionHandler(Exception.class)
    public ModelAndView handleAnythingElse(Exception ex, HttpServletRequest request) {
        if (ex instanceof ErrorResponse errorResponse) {
            HttpStatus status = HttpStatus.valueOf(errorResponse.getStatusCode().value());
            return errorPage(status, status.getReasonPhrase(), friendlyMessageFor(status));
        }
        if (ex instanceof TypeMismatchException) {
            return errorPage(HttpStatus.BAD_REQUEST, "Bad request", friendlyMessageFor(HttpStatus.BAD_REQUEST));
        }
        LOG.log(Level.SEVERE, "Unexpected error on " + request.getMethod() + " " + request.getRequestURI(), ex);
        return errorPage(HttpStatus.INTERNAL_SERVER_ERROR, "Something went wrong",
                "An unexpected error occurred. Please try again; if it keeps happening, contact support.");
    }

    // ---------- helpers ----------

    private ModelAndView errorPage(HttpStatus status, String title, String message) {
        ModelAndView modelAndView = new ModelAndView("error"); // /WEB-INF/views/error.jsp
        modelAndView.setStatus(status);                        // the real HTTP status code, not 200
        modelAndView.addObject("statusCode", status.value());
        modelAndView.addObject("title", title);
        modelAndView.addObject("message", message);
        return modelAndView;
    }

    private String friendlyMessageFor(HttpStatus status) {
        return switch (status) {
            case NOT_FOUND -> "We could not find that page. Check the address, or go back to your dashboard.";
            case METHOD_NOT_ALLOWED -> "That page cannot be opened this way.";
            case BAD_REQUEST -> "The request contained an invalid value.";
            default -> "The request could not be completed.";
        };
    }
}
