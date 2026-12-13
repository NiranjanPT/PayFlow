package com.payflow.exception;

/**
 * A form was submitted without the token of the current session. Usually the
 * page was opened before the session ended (logout, timeout or a server
 * restart). The request is NOT processed; the user is sent to a fresh form.
 */
public class InvalidCsrfTokenException extends RuntimeException {

    private final String redirectPath;

    public InvalidCsrfTokenException(String redirectPath) {
        super("This form expired. Please try again.");
        this.redirectPath = redirectPath;
    }

    /** Where to send the user for a fresh form, e.g. "/login". */
    public String getRedirectPath() {
        return redirectPath;
    }
}
