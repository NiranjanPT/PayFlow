package com.payflow.exception;

public class HistoryExportLimitException extends RuntimeException {

    public HistoryExportLimitException(int limit) {
        super("A CSV export can include up to " + limit + " transactions. Choose a shorter date range and try again.");
    }
}
