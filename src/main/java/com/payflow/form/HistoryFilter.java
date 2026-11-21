package com.payflow.form;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.validation.BindingResult;

import java.time.LocalDate;

/**
 * A date-range filter. It arrives as URL query parameters from a GET form:
 *   /history?from=2026-11-01&to=2026-11-21&page=1
 * GET (not POST) because filtering only reads data: the URL can be
 * bookmarked, shared, refreshed and used for the CSV link.
 * Used by the user's history page and by the admin daily-totals page.
 */
public class HistoryFilter {

    /** Without dates, show the last 30 days (today included). */
    public static final int DEFAULT_DAYS = 30;

    // ISO.DATE = "yyyy-MM-dd", the format an <input type="date"> sends
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate from;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate to;

    /** 0-based page number. */
    private int page;

    /**
     * Fills in missing dates with the default range, then checks that
     * from <= to. Problems are added to bindingResult.
     *
     * @return true if the filter can be used for a query
     */
    public boolean applyDefaultsAndValidate(BindingResult bindingResult) {
        LocalDate today = LocalDate.now();
        if (to == null && !bindingResult.hasFieldErrors("to")) {
            to = today;
        }
        if (from == null && !bindingResult.hasFieldErrors("from")) {
            from = today.minusDays(DEFAULT_DAYS - 1);
        }
        if (bindingResult.hasErrors()) {
            return false; // e.g. "abc" typed as a date: typeMismatch
        }
        if (from.isAfter(to)) {
            bindingResult.rejectValue("to", "range", "'To' must be on or after 'From'");
            return false;
        }
        return true;
    }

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
