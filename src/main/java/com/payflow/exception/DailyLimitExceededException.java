package com.payflow.exception;

import java.math.BigDecimal;

public class DailyLimitExceededException extends TransferException {

    public DailyLimitExceededException(BigDecimal limit, BigDecimal remaining) {
        super("Daily limit of ₹" + limit.toPlainString() + " exceeded. You can send up to ₹"
                + remaining.toPlainString() + " more today.");
    }
}
