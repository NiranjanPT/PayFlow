package com.payflow.exception;

/**
 * Thrown when registration breaks a business rule (username or email already
 * taken). It remembers which form field caused it, so the controller can show
 * the message next to that field.
 *
 * It extends RuntimeException, so Spring rolls back the @Transactional method
 * that throws it.
 */
public class RegistrationException extends RuntimeException {

    private final String field;

    public RegistrationException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
