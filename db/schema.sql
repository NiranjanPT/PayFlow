-- Bootstrap an empty PayFlow database with the mysql command-line client.
-- Run from the project root so SOURCE resolves the paths below.
-- For an existing database, apply only pending migrations individually.

SOURCE db/migrations/V001__initial_schema.sql;
SOURCE db/migrations/V002__transfer_idempotency.sql;
