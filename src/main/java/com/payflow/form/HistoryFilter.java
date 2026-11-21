package com.payflow.form;

import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

/**
 * The history filter. It arrives as URL query parameters from a GET form:
 *   /history?from=2026-11-01&to=2026-11-21&page=1
 * GET (not POST) because filtering only reads data: the URL can be
 * bookmarked, shared, refreshed and used for the CSV link.
 */
public class HistoryFilter {

    // ISO.DATE = "yyyy-MM-dd", the format an <input type="date"> sends
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate from;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate to;

    /** 0-based page number. */
    private int page;

    public LocalDate getFrom() {
        return from;
    }

    public void setFrom(LocalDate from) {
        this.from = from;
    }

    public LocalDate getTo() {
        return to;
    }

    public void setTo(LocalDate to) {
        this.to = to;
    }

    public int getPage() {
        return page;
    }

    public void setPage(int page) {
        this.page = page;
    }
}
