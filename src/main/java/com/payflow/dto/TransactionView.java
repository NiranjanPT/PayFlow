package com.payflow.dto;

import com.payflow.entity.TransactionStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * One line of a statement: a read-only "projection" built directly by the
 * JPQL query in TransactionDaoImpl ("SELECT new com.payflow.dto.TransactionView(...)").
 *
 * Why not show Transaction entities? They hold LAZY links to accounts; the JSP
 * would need fromAccount.vpa after the transaction has closed, which throws
 * LazyInitializationException. This DTO already contains the two VPAs as
 * plain strings, fetched in the same query by a JOIN.
 */
public class TransactionView {

    private static final DateTimeFormatter DISPLAY_FORMAT =
            DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a", Locale.ENGLISH);

    private final Long id;
    private final String referenceId;
    private final LocalDateTime createdAt;
    private final String fromVpa;
    private final String toVpa;          // null when the payee VPA did not exist
    private final BigDecimal amount;
    private final String remark;
    private final TransactionStatus status;
    private final String failureReason;
    private final boolean flagged;

    /** Called by Hibernate; the parameter order must match the SELECT list exactly. */
    public TransactionView(Long id, String referenceId, LocalDateTime createdAt, String fromVpa, String toVpa,
                           BigDecimal amount, String remark, TransactionStatus status,
                           String failureReason, boolean flagged) {
        this.id = id;
        this.referenceId = referenceId;
        this.createdAt = createdAt;
        this.fromVpa = fromVpa;
        this.toVpa = toVpa;
        this.amount = amount;
        this.remark = remark;
        this.status = status;
        this.failureReason = failureReason;
        this.flagged = flagged;
    }

    /** JSTL's fmt:formatDate only understands java.util.Date, so we format java.time here. */
    public String getCreatedAtText() {
        return createdAt.format(DISPLAY_FORMAT);
    }

    /** True when this row was sent FROM the given VPA (otherwise it was received). */
    public boolean isSentFrom(String vpa) {
        return fromVpa.equals(vpa);
    }

    public Long getId() {
        return id;
    }

    public String getReferenceId() {
        return referenceId;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public String getFromVpa() {
        return fromVpa;
    }

    public String getToVpa() {
        return toVpa;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getRemark() {
        return remark;
    }

    public TransactionStatus getStatus() {
        return status;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public boolean isFlagged() {
        return flagged;
    }
}
