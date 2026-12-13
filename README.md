# PayFlow

A UPI-style fund transfer web application built with **Spring MVC 6 (without
Spring Boot)**, **Hibernate 6**, **MySQL** and **JSP**. Users register, get an account
with a virtual payment address (VPA) such as `alice@payflow`, and send money to
each other with a 4-digit PIN. A successful transfer updates both balances and
records the payment atomically. An administrator can review all transactions,
flag suspicious ones, and see daily totals.

## Features

- **Accounts:** register, log in, log out (session-based; passwords and PINs stored as BCrypt hashes).
  Every new user gets ₹10,000 of demo money and the VPA `username@payflow`.
- **Send money** by VPA with amount, remark and PIN. The rules:
  - the PIN must match and the amount must be positive
  - the payee must exist, and you cannot pay yourself
  - your balance must cover the amount
  - you can send at most ₹25,000 per day
- **Safe transfers:**
  - debit, credit and the record happen in one database transaction
  - optimistic locking (`@Version`) stops two simultaneous payments from overspending, and the loser sees "please try again"
  - resubmitting the same completed payment form returns the original reference
  - rule failures are recorded in a separate audit transaction after the payment rolls back
  - every transaction gets a unique reference id
- **Form protection** uses session-bound CSRF tokens and rate limits for login and PIN verification.
- **Dashboard:** balance, VPA and the last 5 transactions.
- **History:** sent and received transactions, a date-range filter, 10 per page, and CSV exports of up to 10,000 matching rows.
- **Admin:**
  - all transactions, with a "flagged only" filter
  - flag or unflag a transaction as suspicious
  - daily transfer totals (a SQL `GROUP BY` report)
- **Error handling:** friendly error pages with correct HTTP status codes (400/403/404/405/500); details go to the server log only.

## Tech stack

| Area | Technology |
|---|---|
| Language / build | Java 25, Maven, WAR packaging |
| Web | Spring Framework 6.2 (Spring MVC), Java-based configuration, no `web.xml` |
| Views | JSP + JSTL 3 (Jakarta), Spring form tags, Bootstrap 5 (CDN) |
| Persistence | JPA with Hibernate 6.6, `EntityManager` + JPQL DAOs, HikariCP pool, MySQL 8+/9 |
| Transactions | Spring TX (`@Transactional`, `REQUIRES_NEW`, optimistic locking) |
| Validation | Hibernate Validator (Jakarta Bean Validation) |
| Security | BCrypt, session login, CSRF tokens, credential attempt limits, role-based access |
| Tests | JUnit 5, Mockito, Spring TestContext + MockMvc, H2 in-memory database |
| Server | Apache Tomcat 10.1 (Cargo Maven plugin for one-command dev runs) |

## Project structure

```
src/main/java/com/payflow/
  config/        WebAppInitializer (replaces web.xml), RootConfig, PersistenceConfig, WebConfig
  controller/    AuthController, HomeController, TransferController, HistoryController,
                 AdminController, GlobalExceptionHandler (@ControllerAdvice)
  interceptor/   Session, administrator access and CSRF checks
  service/       UserService, AccountService, TransferService, TransactionLogService,
                 HistoryService, AdminService, ReferenceIdGenerator
  dao/           UserDao, AccountDao, TransactionDao (interfaces) + *Impl (EntityManager/JPQL)
  entity/        User, Account (@Version), Transaction, Role, TransactionStatus
  form/          RegistrationForm, LoginForm, TransferForm, HistoryFilter, AdminTransactionFilter
  dto/           SessionUser, TransactionView, PageResult, DailyTotal
  exception/     TransferException + 6 rule exceptions, RegistrationException, AccessDenied, NotFound
  util/          CsvUtils
src/main/resources/   db.properties.example, messages.properties
src/main/webapp/      WEB-INF/views/*.jsp (+ common/ and admin/), static/css
src/test/             unit tests (Mockito) and integration tests (H2)
db/                   fresh setup, versioned migrations and optional demo scripts
docs/                 CONCEPTS.md, REQUEST_FLOW.md
```

## Setup

The commands below are for **Windows Command Prompt**. On macOS or Linux, use `/` in paths and `cp` instead of `copy`.

### 1. Prerequisites

| Tool | Version | Check with |
|---|---|---|
| JDK | 25 | `java -version` |
| Maven | 3.9+ | `mvn -v` |
| MySQL | 8.0+ (tested on 9.2) | `mysql --version` |
| Tomcat | 10.1.x | `"%CATALINA_HOME%\bin\version.bat"` |

Set the `JAVA_HOME` and `CATALINA_HOME` environment variables, and put the Maven and MySQL `bin` folders on your `PATH`.
**Reopen the terminal (and VS Code) after changing environment variables.**

### 2. Create the database and a user for the app

```
mysql -u root -p
```
```sql
CREATE DATABASE payflow CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER 'payflow'@'localhost' IDENTIFIED BY 'choose-a-password';
GRANT SELECT, INSERT, UPDATE ON payflow.* TO 'payflow'@'localhost';
exit
```

### 3. Initialize or upgrade the database

For an empty database, run this from the project folder with a database administrator account.

```
mysql -u root -p payflow < db\schema.sql
```

For an existing database with PayFlow's original tables, back up the database, stop the app, and apply `V002` once before deploying the new WAR.

```
mysql -u root -p payflow < db\migrations\V002__transfer_idempotency.sql
```

The original tables correspond to `V001`. `V002` adds the request key and its unique index while preserving existing user, account, and transaction records. Record the applied migration version with your deployment, and apply future migrations in order. Hibernate validates the schema on startup.

To enable the shared demo administrator in a disposable database, optionally run `mysql -u root -p payflow < db\seed.sql`. To reset a disposable demo database, run `mysql -u root -p payflow < db\demo-reset.sql`. **The reset permanently deletes all PayFlow data.**

### 4. Configure the database connection

`db.properties` holds your database password, so it is git-ignored and **not** packaged into the WAR.
For development with `mvn package cargo:run`, create it in the project folder:

```
copy src\main\resources\db.properties.example db.properties
```

Edit `db.password` in that file. (An existing `src\main\resources\db.properties` also still works; if both exist, the one in the project folder wins.)

PayFlow looks for the settings in these places; a later one wins when a key appears in several:

1. `%CATALINA_BASE%\conf\payflow-db.properties` (standalone Tomcat, step 7)
2. `src\main\resources\db.properties` in the project folder (Cargo only)
3. `db.properties` in the project folder (Cargo only)
4. environment variables `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` of the Tomcat process

Setting `PAYFLOW_CONFIG` to the full path of a properties file makes it replace 2 and 3.
If none is found, startup stops with `PayFlow found no database settings (db.url). Looked in: ...`.

### 5. Run the tests

```
mvn test
```

The tests use an in-memory H2 database with test settings that override deployment variables.

### 6. Start the app (development)

```
mvn package cargo:run
```

Open **http://localhost:8080/payflow/** and stop with `Ctrl+C`.
Cargo starts your installed Tomcat 10.1 (from `CATALINA_HOME`) using a temporary configuration in `target/tomcat-run`.

### 7. Deploy to a standalone Tomcat 10.1

```
mvn clean package
copy target\payflow.war "%CATALINA_HOME%\webapps\"
"%CATALINA_HOME%\bin\startup.bat"
```

Run the database setup or upgrade first. Before starting Tomcat, give it the database settings once:

```
copy db.properties "%CATALINA_HOME%\conf\payflow-db.properties"
``` The app is then at http://localhost:8080/payflow/. Stop it with `"%CATALINA_HOME%\bin\shutdown.bat"`.

## Using the app

- **Users:** register at `/payflow/register`. Each new user starts with ₹10,000 and the VPA `username@payflow`. Register two users to send money between them.
- **Administrator:** the optional demo seed creates `admin` / `Admin@123`. For a shared deployment, use an individually provisioned account that a database administrator promotes to `ADMIN`, and retire any pre-existing demo credentials. Sign in again after the role changes.

## Tests

Run the suite with `mvn test`. The CI workflow builds the WAR, checks it for bundled database configuration, and applies the schema migrations to a disposable MySQL database.

| Test class | What it proves |
|---|---|
| `TransferServiceTest` | every transfer rule with Mockito: success, insufficient balance (nothing changed), wrong PIN, daily limit, self-transfer, unknown payee, invalid amount |
| `TransferIntegrationTest` | commit and version increase on H2, failure auditing after rollback, safe concurrent transfers, and duplicate payment handling |
| `UserServiceTest`, `AuthControllerTest` | registration, BCrypt, duplicates, login/logout, the login interceptor |
| `TransferControllerTest` | form validation, the `@ControllerAdvice` messages, success redirect |
| `HistoryServiceTest`, `HistoryControllerTest`, `CsvUtilsTest` | history rules, date filter, paging, CSV escaping and download |
| `AdminControllerTest`, `ErrorHandlingTest` | admin access control, flag/unflag, `GROUP BY` totals, error pages and status codes |

## Documentation

- [docs/REQUEST_FLOW.md](docs/REQUEST_FLOW.md) traces one "send money" request from the JSP form through
  DispatcherServlet, controller, service and DAO to the database commit.
- [docs/CONCEPTS.md](docs/CONCEPTS.md) lists every Spring MVC, Hibernate, Java and SQL concept used, where it
  appears in the code, and what would break without it.

## Known limitations

A learning project that simulates payments with demo balances.

- **Credential attempt counters are per instance.** Login allows 10 failed verifications per client address and PIN verification allows five per account in a five-minute window. Configure Tomcat to resolve client addresses through trusted reverse proxies if you deploy behind one. A multi-instance deployment would need shared counters.
- **Transfer conflicts roll back.** A conflict can require the user to resubmit. Rule declines are audited separately when the database is available.
- **Sessions live in Tomcat's memory.** A cluster would need sticky sessions or shared session storage.
- **Some errors bypass Spring.** Errors that never reach Spring (for example a broken JSP) show Tomcat's default error page.
- **Harmless startup warning:** "No SLF4J providers were found" appears because no logging backend is added; logs go through `java.util.logging`.

## Troubleshooting

| Symptom | Fix |
|---|---|
| `'mvn' is not recognized` | The environment changed after the terminal opened. Close VS Code and all terminals, then reopen. |
| Every page, even the CSS, returns 404 | First check the address: the app lives at http://localhost:8080/payflow/ (`http://localhost:8080/` alone is always 404). Otherwise the app failed to start: scroll up to the first `SEVERE` line. `PayFlow found no database settings` means step 4 is missing; `missing column [request_key]` means step 3 (the `V002` upgrade). |
| "This form expired. Please try again." | The page was opened before your session ended (logout, timeout or a Tomcat restart). The form is shown again with a fresh token; just resubmit it. |
| `Schema-validation: missing table` or missing `request_key` column | Check that Tomcat points at the intended schema. Follow the fresh setup or existing database upgrade in step 3. |
| `Public Key Retrieval is not allowed` | Configure a TLS connection to MySQL. For an isolated local demo, the JDBC URL also supports `allowPublicKeyRetrieval=true`. |
| Port 8080 already in use | Stop the other Tomcat (or the previous `cargo:run`) first. |
