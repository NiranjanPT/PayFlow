package com.payflow.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** One row of the admin "daily totals" report, built by a GROUP BY query. */
public class DailyTotal {

    private final LocalDate day;
    private final Long transferCount;
    private final BigDecimal totalAmount;

    /** Called by Hibernate: CAST(... AS LocalDate), COUNT(...) and SUM(...) in that order. */
    public DailyTotal(LocalDate day, Long transferCount, BigDecimal totalAmount) {
        this.day = day;
        this.transferCount = transferCount;
        this.totalAmount = totalAmount;
    }

    public LocalDate getDay() {
        return day;
    }

    /** e.g. "Sat, 21 Nov 2026" (JSTL cannot format java.time types itself). */
    public String getDayText() {
        return day.format(DateTimeFormatter.ofPattern("EEE, dd MMM yyyy", Locale.ENGLISH));
    }

    public Long getTransferCount() {
        return transferCount;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }
}
