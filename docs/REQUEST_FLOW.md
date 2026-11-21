# Request flow: one "Send money" request, end to end

This document follows a single payment, **alice sends ₹500 to bob@payflow**,
from the moment she presses *Send money* until MySQL has committed it and her
browser shows the confirmation. Every step names the real class and method in
this project, so you can open the file and see it happen.

```
 Browser                 Tomcat                Spring MVC                     Service layer                 Database
 -------                 ------                ----------                     -------------                 --------
 POST /payflow/transfer ─► connector thread
                           CharacterEncodingFilter
                           DispatcherServlet ─► HandlerMapping
                                                AuthInterceptor.preHandle
                                                bind + validate TransferForm
                                                TransferController.transfer ─► [proxy] BEGIN ─────────────────► connection, autocommit off
                                                                               TransferService.transfer
                                                                                 SELECT sender, payee, user ─► reads
                                                                                 check rules
                                                                                 debit / credit (memory)
                                                                                 flush ──────────────────────► UPDATE x2 (version check)
                                                                                 save ───────────────────────► INSERT transaction
                                                                               [proxy] COMMIT ────────────────► COMMIT
                                                flash "success", redirect
 ◄──────────────────────── 302 Location: /payflow/transfer
 GET /payflow/transfer ──► ... TransferController.showTransferForm ─► AccountService (read-only tx) ──────► SELECT new balance
 ◄──────────────────────── 200 HTML (transfer.jsp with the green message)
```

---

## 1. The form in the browser

`src/main/webapp/WEB-INF/views/transfer.jsp`

- `<form:form modelAttribute="transferForm" action="/payflow/transfer" method="post">`
  renders four fields: `payeeVpa`, `amount`, `remark`, `pin` (`form:password`,
  so the PIN is never sent back to the browser).
- The small script at the bottom disables the button after the first click,
  so a double-click cannot submit two payments.

Alice presses **Send money**. The browser sends:

```
POST /payflow/transfer HTTP/1.1
Cookie: JSESSIONID=4F2A...                        (her session, set at login)
Content-Type: application/x-www-form-urlencoded

payeeVpa=bob%40payflow&amount=500&remark=Dinner&pin=1234
```

## 2. Tomcat receives the request

1. A Tomcat **connector thread** reads the HTTP request. This one thread
   carries the request all the way through the steps below.
2. The path starts with `/payflow`, so Tomcat hands the request to the PayFlow web app.
3. Tomcat finds Alice's `HttpSession` using the `JSESSIONID` cookie
   (cookie-only tracking is set in `WebAppInitializer.onStartup()`).
4. **Filter chain**: `CharacterEncodingFilter` (registered in
   `WebAppInitializer.getServletFilters()`) sets the request encoding to UTF-8,
   so a remark like "Chai ☕" or a ₹ sign arrives intact.
5. The servlet mapped to `/` is Spring's **DispatcherServlet**. It was created at
   startup by `WebAppInitializer`, which Tomcat discovered through Spring's
   `SpringServletContainerInitializer` (that's how the app works with no web.xml).

## 3. DispatcherServlet finds the controller

`DispatcherServlet.doDispatch()`:

1. **Handler mapping.** `RequestMappingHandlerMapping` (switched on by `@EnableWebMvc`
   in `WebConfig`) looks up `POST /transfer` and finds
   `TransferController.transfer()` because of its `@PostMapping("/transfer")`.
2. **Interceptors** (registered in `WebConfig.addInterceptors()`, in order):
   - `AuthInterceptor.preHandle()` matches `/**`. The session contains the
     `loggedInUser` badge, so it sets `Cache-Control: no-store` and returns
     `true` (carry on). Without the badge it would redirect to `/login` and the
     controller would never run.
   - `AdminInterceptor` only matches `/admin/**`, so it is skipped here.
3. **Handler adapter.** `RequestMappingHandlerAdapter` prepares each method parameter:

   | Parameter | How Spring fills it |
   |---|---|
   | `@SessionAttribute(SessionUser.SESSION_KEY) SessionUser user` | read from the HttpSession |
   | `@Valid @ModelAttribute("transferForm") TransferForm form` | `new TransferForm()`, then a `WebDataBinder` calls `setPayeeVpa("bob@payflow")`, `setAmount(...)` and so on. The conversion service turns the text `"500"` into `BigDecimal 500`. Then `@Valid` runs **Hibernate Validator** over the annotations in `TransferForm` (`@NotBlank`, `@DecimalMin`, `@Digits`, `@Pattern`). |
   | `BindingResult bindingResult` | collects conversion and validation errors (must come right after the form parameter) |
   | `Model model`, `RedirectAttributes redirectAttributes` | created fresh for this request |

## 4. The controller

`TransferController.transfer()`

```java
if (bindingResult.hasErrors()) {
    addAccountToModel(user, model);
    return "transfer";                 // same page again, with messages; no redirect
}
Transaction transaction = transferService.transfer(user.getId(), form);
```

The input is valid, so the controller calls the service. It has **no
try/catch**: if something goes wrong, the exception travels up to
`GlobalExceptionHandler` (see section 9).

## 5. The transaction starts (the proxy)

The `transferService` field does not hold the plain `TransferService` object.
Because of `@EnableTransactionManagement` (in `PersistenceConfig`) and
`@Transactional` on `transfer()`, Spring injected a **proxy**: a generated
subclass that wraps the real object. Calling `transfer()` on the proxy first runs
Spring's `TransactionInterceptor`:

1. It asks `JpaTransactionManager` (bean in `PersistenceConfig.transactionManager()`)
   for a transaction with propagation `REQUIRED`. None is running yet, so a new one begins.
2. A new **EntityManager** (persistence context) is created from the
   `EntityManagerFactory` and **bound to the current thread**.
3. Hibernate borrows a JDBC connection from the **HikariCP pool**
   (`PersistenceConfig.dataSource()`) and switches off auto-commit. From now on,
   nothing is permanent until COMMIT.

Then the proxy calls the real `TransferService.transfer()`.

## 6. The service does the work

`TransferService.transfer()`. The DAOs' `@PersistenceContext EntityManager`
is a shared proxy, so every DAO call below automatically uses the thread-bound
EntityManager from step 5.

**a) Read** (plain reads take no row locks)

| Code | SQL sent to MySQL (simplified) |
|---|---|
| `accountDao.findByUserId(aliceId)` | `select ... from accounts where user_id=? order by id limit 1` |
| `accountDao.findByVpa("bob@payflow")` | `select ... from accounts where vpa=?` |
| `sender.getUser().getPinHash()` | the lazy `user` proxy loads now: `select ... from users where id=?` |
| `transactionDao.sumSentByUserSince(aliceId, today 00:00)` | `select coalesce(sum(t.amount),0) from transactions t join accounts a on a.id=t.from_account_id where a.user_id=? and t.status='SUCCESS' and t.created_at>=?` |

Both accounts are now **managed entities**: Hibernate keeps a snapshot of
their original values.

**b) Check every rule before changing anything.** In order: amount > 0 →
PIN matches (BCrypt `passwordEncoder.matches`) → not her own VPA → payee
exists → enough balance → today's total + 500 ≤ ₹25,000. All pass.

**c) Move the money in memory**

```java
sender.debit(amount);      // 10000.00 -> 9500.00
receiver.credit(amount);   // 10000.00 -> 10500.00
```

No SQL yet, and no `save()` call needed: dirty checking will notice the changes.

**d) Flush: write the balances now, with the version check**

`accountDao.flush()` makes Hibernate compare each managed entity with its
snapshot and send UPDATEs. They are sorted by id (`hibernate.order_updates`)
so concurrent transfers always lock rows in the same order. Simplified (Hibernate
actually lists every column in the SET part):

```sql
update accounts set balance=9500.00, version=1 where id=2 and version=0;
update accounts set balance=10500.00, version=1 where id=3 and version=0;
```

Each UPDATE must change exactly 1 row. If another payment changed one of these
accounts after we read it, its version is no longer 0, 0 rows change, and
Hibernate throws an optimistic-lock exception (section 9, path C). These
UPDATEs also take **row locks** on both accounts until COMMIT.

**e) Insert the record**

`transactionDao.save(transaction)` calls `entityManager.persist()`. Just before
the insert, `Transaction.onCreate()` (`@PrePersist`) fills `created_at`.
Because the id is `IDENTITY`, the INSERT runs immediately:

```sql
insert into transactions (amount, created_at, failure_reason, flagged, from_account_id,
                          reference_id, remark, status, to_account_id)
values (500.00, '2026-11-21 21:45:03', null, false, 2, 'PF7C1A9E04B2D35F18', 'Dinner', 'SUCCESS', 3);
```

The method returns the `Transaction`.

## 7. COMMIT

Back in the proxy, the method returned normally, so `JpaTransactionManager`
commits:

1. Hibernate flushes anything still pending (nothing is left).
2. **`COMMIT`** on the JDBC connection: MySQL makes the two UPDATEs and the
   INSERT permanent **together**, or not at all.
3. The EntityManager is closed and unbound from the thread. The JDBC connection
   goes **back to the Hikari pool** (it is not really closed).

The entities are now *detached*. The controller can still read fields that were
already loaded (amount, reference id, the payee's VPA), but it could not load a
lazy relationship any more.

## 8. Redirect with a flash message (Post/Redirect/Get)

`TransferController.transfer()` continues:

```java
redirectAttributes.addFlashAttribute("success",
        "Sent ₹500.00 to bob@payflow. Reference: PF7C1A9E04B2D35F18");
return "redirect:/transfer";
```

1. The `"redirect:"` prefix makes Spring create a `RedirectView` (no JSP is rendered).
2. `RedirectView` asks the `SessionFlashMapManager` to park the flash message in
   the **session**, targeted at `/payflow/transfer`.
3. The response is **`302 Found`, `Location: /payflow/transfer`**.

The browser immediately follows with `GET /payflow/transfer`:

1. Same path through Tomcat, the filter and `AuthInterceptor`.
2. `DispatcherServlet` finds the waiting flash message, removes it from the
   session, and copies `success` into the model.
3. `TransferController.showTransferForm()` loads Alice's account through
   `AccountService.findAccountOfUser()` (its own short read-only transaction),
   so the page shows the **new** balance, ₹9,500.00.
4. It returns the view name `"transfer"`. The view resolver from
   `WebConfig.configureViewResolvers()` turns that into
   `/WEB-INF/views/transfer.jsp`, and the model is exposed as request attributes.
5. The JSP (compiled by Tomcat's Jasper into a servlet) renders the HTML.
   `common/header.jspf` prints `${success}` in a green alert using `<c:out>`
   (HTML-escaped).

If Alice now presses F5, the browser repeats only the harmless GET. The
payment cannot be sent twice.

## 9. When things go wrong

**A. Typing mistake** (e.g. amount `abc`, PIN `12`)
The `BindingResult` has errors, so step 4 returns `"transfer"`. The same page is
shown with messages under the fields (the "abc" message comes from
`messages.properties` through `WebConfig.messageSource()`). The service and the
database are never touched.

**B. A business rule fails** (e.g. wrong PIN)
1. `InvalidPinException` is thrown inside the `try` in step 6b.
2. The `catch` calls `transactionLogService.recordFailure(...)`. That is another
   bean, so the call goes through *its* proxy, which sees
   `Propagation.REQUIRES_NEW`:
   - it **suspends** the transfer's transaction (unbinds its EntityManager),
   - starts a brand-new transaction with a second pooled connection,
   - INSERTs the `FAILED` row with the reason "Incorrect transaction PIN",
   - **commits** it, then resumes the transfer's transaction.

   This is safe because step 6b only read data, so the paused transaction holds
   no row locks.
3. The exception is re-thrown. The `TransferService` proxy sees a
   `RuntimeException` and **rolls back** the transfer's transaction. Nothing had
   been written in it anyway; the FAILED row survives because it was already
   committed separately.
4. The exception leaves the controller. `DispatcherServlet` asks its exception
   resolvers, and `ExceptionHandlerExceptionResolver` finds
   `GlobalExceptionHandler.handleTransferRuleBroken()` (it handles every
   `TransferException`). That method adds the flash message
   "Payment failed: Incorrect transaction PIN" and redirects to `/transfer`.

**C. Two payments collide**
Another request changed Alice's account between our read and our UPDATE. The
UPDATE in step 6d changes 0 rows, so Hibernate throws an exception, which the
`@Repository` exception translation turns into Spring's
`ObjectOptimisticLockingFailureException`. The proxy rolls back everything, and
`GlobalExceptionHandler.handleConcurrentUpdate()` shows "Another payment ...
Please try again." No money moved.

**D. A bug** (any other exception)
The proxy rolls back. `GlobalExceptionHandler.handleAnythingElse()` writes the full
stack trace to the server log and shows the friendly `error.jsp` with status
**500**, never the stack trace.

---

## Where each layer lives

| Layer | Class / file | Job in this request |
|---|---|---|
| Startup | `WebAppInitializer`, `RootConfig`, `PersistenceConfig`, `WebConfig` | created DispatcherServlet, the two Spring contexts, the pool, Hibernate, the transaction manager |
| View | `transfer.jsp`, `common/header.jspf` | the form; the flash message |
| Web guard | `AuthInterceptor` | lets only logged-in users through |
| Controller | `TransferController` | binding, validation, calls the service, Post/Redirect/Get |
| Error handling | `GlobalExceptionHandler` | turns exceptions into flash messages or error pages |
| Service | `TransferService` (+ its transaction proxy) | business rules, one transaction |
| Service | `TransactionLogService` | FAILED records in their own transaction |
| DAO | `AccountDao(Impl)`, `TransactionDao(Impl)` | JPQL / EntityManager calls |
| Entities | `Account` (`@Version`), `Transaction`, `User` | the rows, as Java objects |
| Database | `db/schema.sql` | tables, keys, the `CHECK (balance >= 0)` safety net |
