package com.payflow.exception;

public class SelfTransferException extends TransferException {

    public SelfTransferException() {
        super("You cannot send money to your own VPA");
    }
}
