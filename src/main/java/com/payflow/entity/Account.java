package com.payflow.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;

@Entity
@Table(name = "accounts")
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // The OWNING side of the relationship: this field controls the user_id
    // foreign key column. @ManyToOne is EAGER by default in JPA, so we must
    // ask for LAZY explicitly; otherwise every account load also loads its user.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "vpa", nullable = false, unique = true, length = 50)
    private String vpa;

    // BigDecimal is exact. double cannot store 0.1 exactly, and money must not drift.
    @Column(name = "balance", nullable = false, precision = 15, scale = 2)
    private BigDecimal balance;

    // Optimistic locking. Hibernate updates with
    //   UPDATE accounts SET balance=?, version=version+1 WHERE id=? AND version=?
    // If another transaction changed this row since we read it, the version no
    // longer matches, 0 rows are updated, and Hibernate throws an
    // OptimisticLockException instead of silently overwriting the other change.
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    protected Account() {
    }

    public Account(User user, String vpa, BigDecimal balance) {
        this.user = user;
        this.vpa = vpa;
        this.balance = balance;
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public String getVpa() {
        return vpa;
    }

    public void setVpa(String vpa) {
        this.vpa = vpa;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public void setBalance(BigDecimal balance) {
        this.balance = balance;
    }

    // No setVersion(): only Hibernate may change the version.
    public Long getVersion() {
        return version;
    }

    /** Takes money out. The caller (TransferService) checks the balance first. */
    public void debit(BigDecimal amount) {
        this.balance = this.balance.subtract(amount);
    }

    /** Puts money in. */
    public void credit(BigDecimal amount) {
        this.balance = this.balance.add(amount);
    }
}
