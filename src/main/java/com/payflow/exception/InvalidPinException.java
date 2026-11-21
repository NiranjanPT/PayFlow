package com.payflow.exception;

public class InvalidPinException extends TransferException {

    public InvalidPinException() {
        super("Incorrect transaction PIN");
    }
}
