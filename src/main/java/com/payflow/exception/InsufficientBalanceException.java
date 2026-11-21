package com.payflow.exception;

import java.math.BigDecimal;

public class InsufficientBalanceException extends TransferException {

    public InsufficientBalanceException(BigDecimal available) {
        super("Insufficient balance. Available: ₹" + available.toPlainString());
    }
}
