package com.payflow.exception;

/** A logged-in user tried to open a page their role does not allow (HTTP 403). */
public class AccessDeniedException extends RuntimeException {

    public AccessDeniedException(String message) {
        super(message);
    }
}
