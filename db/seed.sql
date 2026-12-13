-- =====================================================================
-- Optional admin for disposable local demos. Run after schema.sql:
--     mysql -u payflow -p payflow < db\seed.sql
--
-- Creates an administrator with a shared demo credential:
--     username: admin      password: Admin@123
-- The admin holds no account, so the PIN is never used; it is set to 0000
-- only because the column is NOT NULL.
-- The values below are BCrypt hashes, never the plain text.
-- =====================================================================

INSERT INTO users (username, full_name, email, password_hash, pin_hash, role)
VALUES ('admin',
        'PayFlow Admin',
        'admin@payflow.local',
        '$2a$10$KQEzL.XjL5fVPluhDzg4LOxFxZrMAy6FbEFMw7sY.aHemXsz9afMO',  -- Admin@123
        '$2a$10$NHKjBYtdmPcjN7hXt/n04e3c50RTaU7R.yWCY.9D1EW6xqk9G0Nx6',  -- 0000
        'ADMIN');
