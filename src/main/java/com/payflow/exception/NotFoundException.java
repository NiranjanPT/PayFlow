package com.payflow.exception;

/** The requested record does not exist (HTTP 404), e.g. flagging transaction id 999. */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
