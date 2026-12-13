package com.payflow.exception;

public class PaymentRequestConflictException extends TransferException {

    public PaymentRequestConflictException() {
        super("This payment request was already used for a different transfer. Review your history before trying again.");
    }
}
