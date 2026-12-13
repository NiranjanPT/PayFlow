-- Existing transfers have a NULL request key and remain available in history.
-- MySQL allows multiple NULL values in a unique index.
ALTER TABLE transactions
    ADD COLUMN request_key VARCHAR(36) NULL,
    ADD CONSTRAINT uk_transactions_sender_request UNIQUE (from_account_id, request_key);
