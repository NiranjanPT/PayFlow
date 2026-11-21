package com.payflow.exception;

public class InvalidAmountException extends TransferException {

    public InvalidAmountException() {
        super("Amount must be greater than zero");
    }
}
