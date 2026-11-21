-- =====================================================================
-- PayFlow schema for MySQL 8+.
-- Hibernate only VALIDATES against this schema; it never creates tables.
--
-- Run (Command Prompt, from the project folder):
--     mysql -u payflow -p payflow < db\schema.sql
--
-- WARNING: drops the PayFlow tables (and all their data) first.
-- =====================================================================

DROP TABLE IF EXISTS transactions;
DROP TABLE IF EXISTS accounts;
DROP TABLE IF EXISTS users;

CREATE TABLE users (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    username      VARCHAR(20)  NOT NULL,
    full_name     VARCHAR(100) NOT NULL,
    email         VARCHAR(100) NOT NULL,
    password_hash VARCHAR(60)  NOT NULL,   -- BCrypt output is always 60 characters
    pin_hash      VARCHAR(60)  NOT NULL,
    role          ENUM('USER', 'ADMIN') NOT NULL DEFAULT 'USER',
    PRIMARY KEY (id),
    CONSTRAINT uk_users_username UNIQUE (username),
    CONSTRAINT uk_users_email    UNIQUE (email)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE accounts (
    id      BIGINT        NOT NULL AUTO_INCREMENT,
    user_id BIGINT        NOT NULL,
    vpa     VARCHAR(50)   NOT NULL,
    balance DECIMAL(15,2) NOT NULL,         -- exact decimal: never FLOAT/DOUBLE for money
    version BIGINT        NOT NULL DEFAULT 0, -- optimistic locking counter (@Version)
    PRIMARY KEY (id),
    CONSTRAINT uk_accounts_vpa  UNIQUE (vpa),
    CONSTRAINT fk_accounts_user FOREIGN KEY (user_id) REFERENCES users (id),
    -- Last line of defence: MySQL itself refuses a negative balance
    CONSTRAINT chk_accounts_balance_not_negative CHECK (balance >= 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE transactions (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    reference_id    VARCHAR(30)   NOT NULL,
    from_account_id BIGINT        NOT NULL,
    to_account_id   BIGINT        NULL,      -- NULL when the payee VPA did not exist
    amount          DECIMAL(15,2) NOT NULL,
    remark          VARCHAR(100)  NULL,
    status          ENUM('SUCCESS', 'FAILED') NOT NULL,
    failure_reason  VARCHAR(255)  NULL,
    flagged         BOOLEAN       NOT NULL DEFAULT FALSE,
    created_at      DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_transactions_reference UNIQUE (reference_id),
    CONSTRAINT fk_transactions_from FOREIGN KEY (from_account_id) REFERENCES accounts (id),
    CONSTRAINT fk_transactions_to   FOREIGN KEY (to_account_id)   REFERENCES accounts (id),
    -- History pages search "my transactions between two dates", so index exactly that
    INDEX idx_transactions_from_date (from_account_id, created_at),
    INDEX idx_transactions_to_date   (to_account_id, created_at),
    INDEX idx_transactions_date      (created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;
