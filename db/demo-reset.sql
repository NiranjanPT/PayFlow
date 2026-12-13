-- This step permanently deletes every PayFlow user, account, and transfer.
-- Use only on a disposable demo database, from the project root with mysql.

DROP TABLE IF EXISTS transactions;
DROP TABLE IF EXISTS accounts;
DROP TABLE IF EXISTS users;

SOURCE db/schema.sql;
