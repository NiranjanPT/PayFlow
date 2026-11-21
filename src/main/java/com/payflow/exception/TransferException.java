package com.payflow.exception;

/**
 * Parent of every "the transfer broke a business rule" exception.
 *
 * - The message is written for the user AND saved as the failure_reason of
 *   the FAILED transaction record.
 * - It is a RuntimeException, so @Transactional rolls back automatically.
 * - GlobalExceptionHandler catches this one type and handles all subclasses.
 */
public abstract class TransferException extends RuntimeException {

    protected TransferException(String message) {
        super(message);
    }
}
