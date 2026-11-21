# PayFlow

A UPI-style fund transfer web application built with **Spring MVC 6 (without
Spring Boot)**, **Hibernate 6**, **MySQL** and **JSP**. Users register, get an account
with a virtual payment address (VPA) such as `alice@payflow`, and send money to
each other with a 4-digit PIN. Every transfer is atomic, concurrency-safe and
recorded. An administrator can review all transactions, flag suspicious ones, and
see daily totals.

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
  - failed attempts are still recorded (status FAILED, with the reason) in a separate transaction
  - every transaction gets a unique reference id
- **Dashboard:** balance, VPA and the last 5 transactions.
- **History:** sent and received transactions, a date-range filter, 10 per page, and a CSV download of the filtered result.
- **Admin:**
  - all transactions, with a "flagged only" filter
  - flag or unflag a transaction as suspicious
  - daily transfer totals (a SQL `GROUP BY` report)
- **Error handling:** friendly error pages with correct HTTP status codes (400/403/404/405/500); details go to the server log only.

## Tech stack

| Area | Technology |
|---|---|
| Language / build | Java 17+ (compiled for 17), Maven, WAR packaging |
| Web | Spring Framework 6.2 (Spring MVC), Java-based configuration, no `web.xml` |
| Views | JSP + JSTL 3 (Jakarta), Spring form tags, Bootstrap 5 (CDN) |
| Persistence | JPA with Hibernate 6.6, `EntityManager` + JPQL DAOs, HikariCP pool, MySQL 8+/9 |
| Transactions | Spring TX (`@Transactional`, `REQUIRES_NEW`, optimistic locking) |
| Validation | Hibernate Validator (Jakarta Bean Validation) |
| Security | BCrypt from `spring-security-crypto` only (no Spring Security), session login, `HandlerInterceptor`s |
| Tests | JUnit 5, Mockito, Spring TestContext + MockMvc, H2 in-memory database |
| Server | Apache Tomcat 10.1 (Cargo Maven plugin for one-command dev runs) |

## Project structure

```
src/main/java/com/payflow/
  config/        WebAppInitializer (replaces web.xml), RootConfig, PersistenceConfig, WebConfig
  controller/    AuthController, HomeController, TransferController, HistoryController,
                 AdminController, GlobalExceptionHandler (@ControllerAdvice)
  interceptor/   AuthInterceptor (login required), AdminInterceptor (ADMIN role required)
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
db/                   schema.sql, seed.sql
docs/                 CONCEPTS.md, REQUEST_FLOW.md
```

## Setup

The commands below are for **Windows Command Prompt**. On macOS or Linux, use `/` in paths and `cp` instead of `copy`.

### 1. Prerequisites

| Tool | Version | Check with |
|---|---|---|
| JDK | 17 or newer (tested on 25) | `java -version` |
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
GRANT ALL PRIVILEGES ON payflow.* TO 'payflow'@'localhost';
exit
```

### 3. Create the tables and the admin user

From the project folder:

```
mysql -u payflow -p payflow < db\schema.sql
mysql -u payflow -p payflow < db\seed.sql
```

`schema.sql` drops and recreates the tables, so running it again **deletes all data**.
Hibernate only *validates* the schema (`hibernate.hbm2ddl.auto=validate`); it never changes it.

### 4. Configure the database connection

```
copy src\main\resources\db.properties.example src\main\resources\db.properties
```

Edit `db.properties` and set `db.password`. The file is git-ignored, so your password is never committed.
Copy **all** keys: the app refuses to start if one is missing.

### 5. Run the tests

```
mvn test
```

The tests use an in-memory H2 database, so MySQL isn't needed for this step.

### 6. Start the app (development)

```
mvn package cargo:run
```

Open **http://localhost:8080/payflow/** and stop with `Ctrl+C`.
Cargo starts your installed Tomcat 10.1 (from `CATALINA_HOME`) using a throwaway configuration in `target/tomcat-run`.

### 7. Deploy to a standalone Tomcat 10.1

```
mvn clean package
copy target\payflow.war "%CATALINA_HOME%\webapps\"
"%CATALINA_HOME%\bin\startup.bat"
```

The app is then at http://localhost:8080/payflow/. Stop it with `"%CATALINA_HOME%\bin\shutdown.bat"`.

## Using the app

- **Users:** register at `/payflow/register`. Each new user starts with ₹10,000 and the VPA `username@payflow`. Register two users to send money between them.
- **Administrator:** log in as `admin` / `Admin@123` (created by `seed.sql`; change it in a real deployment).

## Tests

52 tests, run with `mvn test`:

| Test class | What it proves |
|---|---|
| `TransferServiceTest` | every transfer rule with Mockito: success, insufficient balance (nothing changed), wrong PIN, daily limit, self-transfer, unknown payee, invalid amount |
| `TransferIntegrationTest` | on H2: commit and version increase; the FAILED record survives the rollback (`REQUIRES_NEW`); two concurrent transfers from one account never overdraw it (repeated 5×) |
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

This is a learning project, not a production payment system.

- **No CSRF tokens.** They would need Spring Security, which is deliberately out of scope. Transfers still need the PIN, and logout uses POST.
- **No PIN or password lockout** after repeated wrong attempts.
- **Collisions are not recorded.** When two transfers collide, the losing attempt is rolled back and the user is asked to retry, but no FAILED record is written. Rule failures are always recorded.
- **Sessions live in Tomcat's memory,** so a cluster of servers would need sticky sessions or shared session storage.
- **The database password is packaged into the WAR** (`WEB-INF/classes/db.properties`). Production systems use server-managed connection pools (JNDI) or secret stores.
- **Some errors bypass Spring.** Errors that never reach Spring (for example a broken JSP) show Tomcat's default error page.
- **Harmless startup warning:** "No SLF4J providers were found" appears because no logging backend is added; logs go through `java.util.logging`.

## Troubleshooting

| Symptom | Fix |
|---|---|
| `'mvn' is not recognized` | The environment changed after the terminal opened. Close VS Code and all terminals, then reopen. |
| Every page, even the CSS, returns 404 | The app failed to start. Scroll up to the first `SEVERE` line in the Tomcat output. Usually `db.properties` is missing or incomplete (e.g. `Required key 'hibernate.hbm2ddl.auto' not found`). |
| `Schema-validation: missing table` | Run `db\schema.sql` (step 3). |
| `Public Key Retrieval is not allowed` | Add `?allowPublicKeyRetrieval=true` to `db.url`. |
| Port 8080 already in use | Stop the other Tomcat (or the previous `cargo:run`) first. |
