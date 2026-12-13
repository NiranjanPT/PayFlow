package com.payflow.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "users", uniqueConstraints = {
        @UniqueConstraint(name = User.USERNAME_UNIQUE_KEY, columnNames = "username"),
        @UniqueConstraint(name = User.EMAIL_UNIQUE_KEY, columnNames = "email")
})
public class User {

    public static final String USERNAME_UNIQUE_KEY = "uk_users_username";
    public static final String EMAIL_UNIQUE_KEY = "uk_users_email";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY) // MySQL AUTO_INCREMENT
    private Long id;

    @Column(name = "username", nullable = false, length = 20)
    private String username;

    @Column(name = "full_name", nullable = false, length = 100)
    private String fullName;

    @Column(name = "email", nullable = false, length = 100)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 60)
    private String passwordHash;

    @Column(name = "pin_hash", nullable = false, length = 60)
    private String pinHash;

    // STRING stores "USER"/"ADMIN". The default (ORDINAL) would store 0/1,
    // which silently breaks if someone reorders the enum.
    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false)
    private Role role;

    // The inverse side of Account.user. mappedBy = "user" means the accounts
    // table owns the foreign key; this list adds no column of its own.
    // LAZY: accounts are read from the database only when this list is used.
    @OneToMany(mappedBy = "user", fetch = FetchType.LAZY)
    private List<Account> accounts = new ArrayList<>();

    /** Required by JPA: Hibernate creates the object first, then fills the fields. */
    protected User() {
    }

    public User(String username, String fullName, String email,
                String passwordHash, String pinHash, Role role) {
        this.username = username;
        this.fullName = fullName;
        this.email = email;
        this.passwordHash = passwordHash;
        this.pinHash = pinHash;
        this.role = role;
    }

    // No setId(): the database generates the id.
    public Long getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public String getPinHash() {
        return pinHash;
    }

    public void setPinHash(String pinHash) {
        this.pinHash = pinHash;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public List<Account> getAccounts() {
        return accounts;
    }

    public void setAccounts(List<Account> accounts) {
        this.accounts = accounts;
    }
}
