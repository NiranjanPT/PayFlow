package com.payflow.exception;

public class PayeeNotFoundException extends TransferException {

    public PayeeNotFoundException(String vpa) {
        super("No PayFlow user has the VPA " + vpa);
    }
}
