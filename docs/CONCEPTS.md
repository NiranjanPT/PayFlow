# PayFlow: Concepts

Every concept used in the project, where it lives, what it means in plain
words, and what breaks without it. Updated after each phase.

---

# Phase 1: Skeleton, configuration, database connection

> Phase 2 removed the temporary status page (`HomeController.home()`,
> `DatabaseInfoService`, `home.jsp`, `HomeControllerTest`). The entries below
> point to where each concept lives now. The old code is still in git:
> `git show 4b25132:src/main/java/com/payflow/service/DatabaseInfoService.java`

### The journey of one request in Phase 1 (the original status page)

```
Browser: GET http://localhost:8080/payflow/
  -> Tomcat (servlet container) picks the "payflow" web app from the URL
  -> CharacterEncodingFilter (sets UTF-8)
  -> DispatcherServlet (front controller, mapped to "/")
  -> HomeController.home()          [servlet/web context]
  -> DatabaseInfoService.describeDatabase()   [root context]
  -> HikariCP pool -> MySQL         (borrow a connection, read metadata, return it)
  <- controller returns "home"
  -> ViewResolver: "home" -> /WEB-INF/views/home.jsp
  -> JSP + JSTL render HTML -> Browser
```

## A. Build (Maven)

### 1. Maven POM and WAR packaging
- **Where:** `pom.xml`, `<packaging>war</packaging>` and `<finalName>payflow</finalName>`
- **What:** The POM is the project's recipe: which libraries to download and how to build. `war` packs the classes, jars and JSPs into one web archive Tomcat can deploy.
- **If removed:** Maven defaults to `jar` packaging. You get a plain JAR with no `WEB-INF` structure that Tomcat cannot deploy as a web app.

### 2. Dependency scopes (compile, provided, runtime, test)
- **Where:** `pom.xml`: servlet-api is `provided`, mysql-connector-j is `runtime`, h2/junit/spring-test are `test`
- **What:** The scope says when a jar is needed. `provided` = the server already has it, so keep it out of the WAR. `runtime` = not needed to compile, needed to run. `test` = only for `mvn test`.
- **If removed:** Without `provided`, the Servlet API jar is copied into the WAR. Tomcat refuses to load it and logs a warning; in older servers duplicate API jars caused `ClassCastException`s. Without `test`, H2 and JUnit would ship to production.

### 3. BOM (Bill of Materials)
- **Where:** `pom.xml`, `<dependencyManagement>` importing `spring-framework-bom` and `junit-bom`
- **What:** A BOM fixes one version for a whole family of jars. That's why `spring-webmvc`, `spring-orm` and `spring-test` have no `<version>` tag but are all guaranteed to be 6.2.19.
- **If removed:** The build fails with "dependencies.dependency.version is missing". If you add versions by hand, you risk mixing Spring versions, which gives `NoSuchMethodError` at runtime.

### 4. The `-parameters` compiler flag
- **Where:** `pom.xml`, `<maven.compiler.parameters>true</maven.compiler.parameters>`
- **What:** Keeps method parameter names (like `amount`) in the compiled class. Spring 6 uses them to match `@RequestParam String amount` to the form field named `amount`.
- **If removed:** Any `@RequestParam` / `@PathVariable` without an explicit name fails at runtime with "parameter name information not available via reflection. Ensure that the compiler uses the '-parameters' flag".

### 5. Cargo Maven plugin
- **Where:** `pom.xml`, the `cargo-maven3-plugin` block
- **What:** Development convenience: `mvn package cargo:run` starts your installed Tomcat 10.1 (`CATALINA_HOME`) with PayFlow deployed at `/payflow`. It uses a throwaway copy of the config in `target/tomcat-run`.
- **If removed:** Nothing breaks. You copy `target/payflow.war` into Tomcat's `webapps` folder by hand and run `startup.bat`.

## B. Startup: how Tomcat and Spring come alive

### 6. No web.xml: ServletContainerInitializer and WebApplicationInitializer
- **Where:** `config/WebAppInitializer.java` (whole class)
- **What:** Servlet 3.0+ lets a jar register startup code. `spring-web.jar` registers `SpringServletContainerInitializer`, which tells Tomcat to call every `WebApplicationInitializer` class it finds. Ours is one (through its parent class), and Tomcat logs "1 Spring WebApplicationInitializers detected".
- **If removed:** Tomcat finds no web.xml and no initializer. No DispatcherServlet is created, so every URL returns 404.

### 7. DispatcherServlet (front controller pattern)
- **Where:** created by `WebAppInitializer` (parent class); mapped in `getServletMappings()` to `"/"`
- **What:** One central servlet receives every request and routes it: it finds the controller method, calls it, then asks the view resolver which JSP to render. Like a hospital reception desk sending each patient to the right doctor.
- **If removed / mapped wrongly:** No mapping = nothing handled, 404 everywhere. Mapping to `"/*"` instead of `"/"` makes DispatcherServlet also catch the internal forward to `login.jsp`, which it cannot map, giving a 404 instead of the page.

### 8. Two contexts: root vs servlet (parent and child)
- **Where:** `WebAppInitializer.getRootConfigClasses()` returns `RootConfig`; `getServletConfigClasses()` returns `WebConfig`
- **What:** The root context holds the "back office" (services, DAOs, DataSource, transactions). The servlet context holds the "front desk" (controllers, view resolver). The child (web) can use beans from the parent, but the parent can never see controllers.
- **If removed:** If `getRootConfigClasses()` returned `null`, there would be no `UserService`, DAOs or `DataSource`. Startup fails with `NoSuchBeanDefinitionException` when Spring tries to build `AuthController`.

### 9. Servlet Filter (CharacterEncodingFilter)
- **Where:** `WebAppInitializer.getServletFilters()`
- **What:** A filter runs before the DispatcherServlet on every request, like a security guard at the door. This one forces UTF-8 for reading form data and writing pages.
- **If removed:** Tomcat reads POSTed form data as ISO-8859-1, so a name like "Zoë" or the "₹" sign arrives garbled.

### 10. @Configuration and @Bean
- **Where:** `config/PersistenceConfig.java`: methods `dataSource()`, `entityManagerFactory()`, `transactionManager()`
- **What:** `@Configuration` marks a class as Spring setup written in Java. Each `@Bean` method returns an object that Spring creates once (a singleton), stores, and hands to whoever needs it.
- **If removed:** Without `@Bean` on `dataSource()`, there is no DataSource. `entityManagerFactory(DataSource dataSource)` cannot be called, and startup fails with `NoSuchBeanDefinitionException`.

### 11. @ComponentScan and stereotype annotations (@Controller, @Service)
- **Where:** `RootConfig` scans `com.payflow.service` and `com.payflow.dao`; `WebConfig` scans `com.payflow.controller`. `AuthController` has `@Controller`; `UserService` has `@Service`; `UserDaoImpl` has `@Repository`.
- **What:** Spring searches those packages for classes with stereotype annotations and creates a bean for each one automatically, so we don't write a `@Bean` method per class.
- **If removed:** Remove the scan in `RootConfig` (or `@Service`) and `UserService` is never created: `NoSuchBeanDefinitionException` at startup. Remove `@Controller` from `AuthController` and `/login` returns 404.

### 12. @Import
- **Where:** `RootConfig`, `@Import(PersistenceConfig.class)`
- **What:** Pulls another configuration class into this one, so the root context = `RootConfig` + `PersistenceConfig`. It keeps database setup in its own file.
- **If removed:** `PersistenceConfig` is not loaded, so there's no DataSource. the DAOs cannot get an `EntityManager` and startup fails.

### 13. Dependency Injection (constructor injection) and the IoC container
- **Where:** `UserService(UserDao, AccountDao, PasswordEncoder)`, `HomeController(AccountService)`, `AuthController(UserService)`, `PersistenceConfig(Environment)`
- **What:** Classes don't create their own helpers with `new`; they list them in the constructor and Spring (the IoC container) passes them in. "Inversion of Control" = Spring, not your code, controls object creation. With one constructor, `@Autowired` is optional. Fields can be `final`, and tests can pass in a fake.
- **If removed:** If `UserService` did `new UserDaoImpl()` itself, Spring would never inject that DAO's `EntityManager`: a `NullPointerException` on the first query, and no way to swap in a Mockito fake (Phase 3).

## C. Web layer (Spring MVC)

### 14. @EnableWebMvc and WebMvcConfigurer
- **Where:** `config/WebConfig.java`, class annotations and `implements WebMvcConfigurer`
- **What:** `@EnableWebMvc` switches on Spring MVC's full setup (handler mappings, data binding, validation support). `WebMvcConfigurer` gives us hook methods to customise it, such as view resolvers and static files.
- **If removed:** DispatcherServlet falls back to bare defaults and silently ignores our `configureViewResolvers` and `addResourceHandlers`. `"login"` no longer maps to `/WEB-INF/views/login.jsp`, the login interceptor is not registered, and the CSS returns 404.

### 15. @GetMapping and Model
- **Where:** `HomeController.dashboard(...)` with `@GetMapping("/dashboard")` and `model.addAttribute("account", account)`
- **What:** `@GetMapping("/dashboard")` says "call this method for GET requests to `/dashboard`". The `Model` is a bag of data handed to the view; `addAttribute("account", ...)` makes `${account}` available in the JSP.
- **If removed:** Without `@GetMapping`, the URL returns 404. Without `addAttribute`, the dashboard falls into its "no account" branch and shows the admin message to a normal user.

### 16. ViewResolver and logical view names
- **Where:** `WebConfig.configureViewResolvers()` with `registry.jsp("/WEB-INF/views/", ".jsp")`; e.g. `AuthController.showLoginForm()` returns `"login"`
- **What:** Controllers return a short logical name, not a file path. The resolver adds prefix + suffix: `"login"` becomes `/WEB-INF/views/login.jsp`. You can move or rename the views folder in one place.
- **If removed:** The controller's `"login"` is not turned into a JSP path, so the request fails (404 or a forward loop) instead of showing the page.

### 17. Static resource handler
- **Where:** `WebConfig.addResourceHandlers()`, `/static/**` maps to `src/main/webapp/static/`
- **What:** Because DispatcherServlet receives every URL, we must tell it which URLs are plain files (CSS, images) to send back as-is.
- **If removed:** `/payflow/static/css/payflow.css` returns 404 and the page loses its custom style (Bootstrap from the CDN still loads).

## D. Views (JSP + JSTL)

### 18. JSPs inside WEB-INF
- **Where:** `src/main/webapp/WEB-INF/views/*.jsp`
- **What:** Browsers can never request files under `WEB-INF` directly; only a server-side forward can reach them. Every page therefore has to go through a controller.
- **If removed (JSPs moved outside WEB-INF):** Anyone could open `/payflow/views/dashboard.jsp` directly, skipping both the controller and the login interceptor (#53), which only guards requests that go through DispatcherServlet.

### 19. JSTL and Expression Language: `<c:out>`, `<c:url>`, `${...}`
- **Where:** `common/header.jspf`: `<c:out value="${success}"/>`, `<c:url value='/static/css/payflow.css'/>`; every page declares `<%@ taglib prefix="c" uri="jakarta.tags.core" %>`
- **What:** `${success}` (EL) reads a model or request attribute. `<c:out>` prints it with HTML escaping, so `<script>` shows as text and never runs. `<c:url>` adds the context path `/payflow` in front of links.
- **If removed:** A bare `${...}` doesn't escape HTML, so a payment remark like `<script>...</script>` would run in the payee's browser (an XSS attack). Without `<c:url>`, the CSS link points to `localhost:8080/static/...` (no `/payflow`) and returns 404.

## E. Persistence (database)

### 20. @PropertySource and Environment
- **Where:** `PersistenceConfig`: `@PropertySource("classpath:db.properties")`, then `env.getRequiredProperty("db.url")` in `dataSource()`
- **What:** Loads key=value settings from a file into Spring's `Environment`, so credentials live outside the code. `getRequiredProperty` fails fast if a key is missing, instead of carrying on with `null`.
- **If removed:** Every `getRequiredProperty` throws `IllegalStateException: Required key 'db.driver' not found`. If the file itself is missing, startup fails with "I/O failure while processing configuration class PersistenceConfig" (you saw this on the first Cargo run).

### 21. DataSource and connection pooling (HikariCP)
- **Where:** `PersistenceConfig.dataSource()`
- **What:** Opening a MySQL connection is slow (network plus a login handshake). A pool opens up to 10 connections once and lends them out per request, like taxis waiting at a stand instead of calling one from the depot every time. Spring calls the pool's `close()` at shutdown.
- **If removed (e.g. a non-pooling DataSource):** Every request opens and closes a brand-new connection: slower pages, and under load MySQL hits its connection limit ("Too many connections").

### 22. JPA, Hibernate, and the EntityManagerFactory
- **Where:** `PersistenceConfig.entityManagerFactory()`: `LocalContainerEntityManagerFactoryBean`, `HibernateJpaVendorAdapter`, `setPackagesToScan("com.payflow.entity")`
- **What:** JPA is the standard (interfaces like `EntityManager`); Hibernate is the implementation that generates the SQL. The factory starts Hibernate once and finds `@Entity` classes in `com.payflow.entity` (none yet; they arrive in Phase 2). Hibernate detects the SQL dialect (MySQL or H2) from the connection by itself.
- **If removed:** No Hibernate. In Phase 2 the DAOs could not get an `EntityManager`, and startup would fail.

### 23. `hibernate.hbm2ddl.auto`: validate vs create-drop
- **Where:** set in `entityManagerFactory()` from `db.properties`: `validate` for MySQL, `create-drop` for tests
- **What:** `validate` = compare entities to existing tables and refuse to start on a mismatch; never touch the schema. `create-drop` = build tables from entities at startup and drop them at shutdown. That's perfect for a throwaway H2 test database.
- **If removed / set wrongly:** `update` on a real database lets Hibernate silently change production tables. `create` drops all real data on every restart. Leaving it unset gives no safety check at all.

### 24. Transaction manager and @EnableTransactionManagement
- **Where:** `PersistenceConfig.transactionManager()` returns a `JpaTransactionManager`; `@EnableTransactionManagement` sits on `PersistenceConfig`
- **What:** `@EnableTransactionManagement` makes Spring wrap `@Transactional` beans in a proxy. The proxy asks the transaction manager to begin, then commit (normal return) or roll back (exception). This is the base for Phase 3's "debit + credit in one transaction".
- **If removed:** Without `@EnableTransactionManagement`, `@Transactional` is silently ignored: a crash after the debit would leave the money gone from one account and never arriving in the other. Without the manager bean, calling a `@Transactional` method fails with `NoSuchBeanDefinitionException`.

### 25. JDBC Connection, DatabaseMetaData, try-with-resources
- **Where:** Phase 1's `DatabaseInfoService.describeDatabase()` (removed in Phase 2; see the `git show` command at the top of this phase). Today our code never touches raw JDBC: Hibernate borrows and returns connections for us.
- **What:** `dataSource.getConnection()` borrows a connection from the pool; `getMetaData()` asks the database who it is ("MySQL 9.2.0"). `try (...)` calls `close()` automatically, and for a pooled connection `close()` means "give it back to the pool".
- **If removed (no try-with-resources):** Each page view keeps one connection forever. After 10 views the pool is empty, and the 11th request waits 30 s and fails with "Connection is not available, request timed out". (This is the Phase 1 experiment.)

## F. Testing

### 26. Spring TestContext: @SpringJUnitWebConfig
- **Where:** `AuthControllerTest` and `UserServiceTest`, class annotation `@SpringJUnitWebConfig(classes = { RootConfig.class, WebConfig.class })`
- **What:** Starts the real Spring contexts (`RootConfig` + `WebConfig`) inside JUnit 5, with a mock servlet environment instead of Tomcat. Combines `@ExtendWith(SpringExtension.class)`, `@ContextConfiguration` and `@WebAppConfiguration`.
- **If removed:** `@Autowired WebApplicationContext` stays `null`, so the test throws `NullPointerException`. Without the web part, `@EnableWebMvc` cannot start (it needs a ServletContext).

### 27. MockMvc
- **Where:** `AuthControllerTest.setUp()` and every test in that class
- **What:** Sends a fake HTTP request through the real DispatcherServlet in milliseconds, without starting Tomcat. We check the status, redirect URL, view name, model and flash messages. It doesn't compile or render the JSP, so JSP typos only show up in a real Tomcat.
- **If removed:** You could only test the controller by deploying to Tomcat and clicking around: slow, manual, and not part of `mvn package`.

### 28. Test classpath override plus H2 in-memory database
- **Where:** `src/test/resources/db.properties` (H2, `create-drop`) vs `src/main/resources/db.properties` (MySQL, `validate`)
- **What:** During tests Maven puts `test-classes` before `classes`, so `classpath:db.properties` finds the H2 file first. The same `PersistenceConfig` code runs against an in-memory database that needs no installation and vanishes after the run.
- **If removed:** Tests would hit your real MySQL. They would fail on any machine without your password, and could mess up real data.

## G. Project hygiene

### 29. Git-ignored secrets with a committed `.example`
- **Where:** `.gitignore` lists `src/main/resources/db.properties`; `db.properties.example` is committed
- **What:** The real password stays only on your machine. The example file shows teammates exactly which keys they need to fill in.
- **If removed:** The first `git push` publishes your database password to GitHub, where bots scan for leaked credentials within minutes.

---

# Phase 2: Entities, schema, DAOs, register/login/logout, interceptor

### The journey of a login request

```
Browser: POST /payflow/login  (username, password)
  -> AuthInterceptor? skipped: /login is excluded
  -> AuthController.login(@Valid LoginForm, BindingResult, ...)
       blank fields?          -> return "login"  (same page, field errors)
  -> UserService.login()      @Transactional(readOnly = true)
  -> UserDao.findByUsername() JPQL: SELECT u FROM User u WHERE u.username = :username
  -> BCrypt.matches(typed password, stored hash)
       wrong?                 -> flash "Invalid username or password", redirect:/login
  -> changeSessionId() + session.setAttribute("loggedInUser", SessionUser)
  -> redirect:/dashboard  -> AuthInterceptor finds the badge -> HomeController.dashboard()
```

## H. Database schema and entity mapping

### 30. Hand-written schema + `hbm2ddl.auto=validate`
- **Where:** `db/schema.sql` (tables, keys, `ENUM`, `CHECK (balance >= 0)`, indexes); `db/seed.sql` (admin user)
- **What:** In a real company, DBAs control the schema with reviewed SQL scripts, not Hibernate. At startup Hibernate only *checks* that each entity matches its table. The `CHECK` constraint is a last safety net: even buggy Java can't store a negative balance.
- **If removed:** Without `schema.sql`, `validate` stops startup: "Schema-validation: missing table [users]". Without the `CHECK`, a bug in the transfer code could save a negative balance unnoticed.

### 31. `@Entity`, `@Table`, `@Id`, `@GeneratedValue(IDENTITY)`, `@Column`
- **Where:** `entity/User.java`, `Account.java`, `Transaction.java`
- **What:** `@Entity` = "Hibernate, this class is a table row". `@Table`/`@Column` give the exact names (plain Hibernate does NOT turn `fullName` into `full_name` for you). `IDENTITY` = MySQL's `AUTO_INCREMENT` makes the id.
- **If removed:** Drop `@Column(name = "full_name")` and Hibernate looks for a column literally called `fullName`, so `validate` fails at startup. Drop `@Entity` and JPQL fails with "User is not mapped".

### 32. Protected no-argument constructor
- **Where:** `protected User() { }` (and in `Account`, `Transaction`)
- **What:** Hibernate builds objects by calling the empty constructor, then filling fields from the row. `protected` lets Hibernate use it while discouraging our code from making half-empty objects.
- **If removed:** With only the full constructor, Hibernate fails: "No default (no-argument) constructor for class User".

### 33. `@Enumerated(EnumType.STRING)`
- **Where:** `User.role`, `Transaction.status`
- **What:** Stores the enum's name (`"ADMIN"`) instead of its position (`1`). The data stays readable, and reordering the enum can't change meaning.
- **If removed:** The default `ORDINAL` stores 0/1. If someone later adds `AUDITOR` at the top of the enum, every existing ADMIN silently becomes something else. (It would also no longer match the `ENUM` column, so `validate` would fail.)

### 34. `@ManyToOne(fetch = LAZY)` + `@JoinColumn`: the owning side
- **Where:** `Account.user` (`user_id`); `Transaction.fromAccount` / `toAccount`
- **What:** "Many accounts belong to one user." The side with `@JoinColumn` owns the foreign key column. JPA makes `@ManyToOne` EAGER by default, so we ask for LAZY: Hibernate puts a lightweight *proxy* there and loads the real user only if it's used.
- **If removed (left EAGER):** Every query for 20 transactions would also fetch 40 accounts and their users, often as extra SELECTs (the "N+1 queries" problem). Pages get slow as data grows.

### 35. `@OneToMany(mappedBy = "user")`: the inverse side
- **Where:** `User.accounts`
- **What:** The same relationship seen from the user's side. `mappedBy` says "the foreign key is managed by `Account.user`; don't create another column or join table". It's LAZY by default.
- **If removed (`mappedBy` missing):** Hibernate treats it as a *separate* relationship and expects a join table `users_accounts`, so `validate` fails on startup.

### 36. Lazy loading and `LazyInitializationException`
- **Where:** comment in `dashboard.jsp`; the reason `SessionUser` exists
- **What:** A lazy proxy can only load its data while the `EntityManager` (database session) is open, i.e. inside the `@Transactional` service method. JSPs run *after* the transaction has closed, so they must only use data that was already loaded.
- **If removed (using `${account.user.fullName}` in the JSP):** "could not initialize proxy - no Session", a 500 error. (This is the Phase 2 experiment.)

### 37. `@Version`: optimistic locking (set up now, used in Phase 3)
- **Where:** `Account.version`, column `accounts.version`
- **What:** Each UPDATE becomes `... SET balance=?, version=version+1 WHERE id=? AND version=?`. If someone else updated the row first, the version no longer matches, 0 rows change, and Hibernate throws `OptimisticLockException` instead of overwriting.
- **If removed:** Two simultaneous transfers both read 10,000, both write their own result, and one debit is lost: a "lost update".

### 38. `BigDecimal` for money and `compareTo` vs `equals`
- **Where:** `Account.balance` (`DECIMAL(15,2)`), `UserService.OPENING_BALANCE`, `UserServiceTest`
- **What:** `double` stores binary fractions, so `0.1 + 0.2 = 0.30000000000000004`. `BigDecimal` is exact. Use `compareTo` to compare amounts: `equals` also compares scale, so `10000` vs `10000.00` is "not equal".
- **If removed (double):** Rounding errors pile up across millions of transfers, and the bank's books don't balance.

### 39. `@PrePersist`: JPA lifecycle callback
- **Where:** `Transaction.onCreate()`
- **What:** Hibernate calls this method automatically just before INSERTing a new transaction row, so `created_at` is always filled without every caller remembering to set it.
- **If removed:** Any code that forgets `setCreatedAt` hits the `NOT NULL` column and the INSERT fails.

## I. DAO layer

### 40. `EntityManager` and `@PersistenceContext`
- **Where:** `UserDaoImpl`, `AccountDaoImpl`: field `entityManager`; methods `persist()` and `find()`
- **What:** The `EntityManager` is JPA's main API (save, find, query). Spring injects a thread-safe *proxy* that routes each call to the `EntityManager` of the current thread's transaction. `persist` queues an INSERT; `find` loads by primary key.
- **If removed:** With no `@PersistenceContext`, the field stays `null`, giving a `NullPointerException` on the first query.

### 41. JPQL with named parameters
- **Where:** `UserDaoImpl.findByUsername()`, `existsByUsername()`; `AccountDaoImpl.findByUserId()`
- **What:** JPQL is SQL written against classes and fields (`User u`, `u.username`), so Hibernate translates it for MySQL or H2. `:username` is a bind parameter: the value travels separately from the query text, so input can't change the query. `getResultStream().findFirst()` returns an empty `Optional` instead of throwing like `getSingleResult()` does.
- **If removed (string concatenation):** `"... WHERE u.username = '" + input + "'"` is SQL injection: typing `' OR '1'='1` could match every user.

### 42. DAO pattern: interface + implementation
- **Where:** `UserDao` / `UserDaoImpl`, `AccountDao` / `AccountDaoImpl`
- **What:** Services depend on the interface, a promise of *what* can be done, not *how*. Unit tests can hand the service a Mockito fake of the interface (Phase 3), and the storage could change without touching services.
- **If removed (services use `EntityManager` directly):** Query code is copy-pasted across services, and service tests need a real database for everything.

### 43. `@Repository` + `PersistenceExceptionTranslationPostProcessor`
- **Where:** `@Repository` on the DAO classes; `PersistenceConfig.exceptionTranslation()`
- **What:** `@Repository` marks a DAO bean. The post-processor wraps those beans so Hibernate/JPA exceptions come out as Spring's `DataAccessException` family (e.g. `DataIntegrityViolationException` for a duplicate key), so services never see Hibernate-specific types. It's `static` because post-processors must exist before other beans.
- **If removed:** Duplicate-key errors surface as raw `jakarta.persistence.PersistenceException` / Hibernate exceptions, which tie the upper layers to Hibernate.

### 44. `@Transactional` on services, `readOnly`, rollback rules
- **Where:** `UserService.register()` (`@Transactional`), `UserService.login()` and `AccountService.findAccountOfUser()` (`readOnly = true`)
- **What:** `register` saves the user AND the account in one transaction: both or neither. A `RuntimeException` (like `RegistrationException`) means rollback. `readOnly = true` tells Hibernate it can skip checking loaded objects for changes (faster) and documents intent.
- **If removed:** Without `@Transactional` on `register`, a failure after `userDao.save(user)` would leave a user with no account. (No transaction would also mean `persist` is never flushed: "No EntityManager with actual transaction available".)

### 45. `Optional`
- **Where:** `UserDao.findByUsername()`, `UserService.login()`, `AccountService.findAccountOfUser()`
- **What:** A box that may be empty. The return type itself tells the caller "this might not exist, handle it", instead of returning `null` and hoping they check.
- **If removed (return null):** A forgotten null check becomes a `NullPointerException` on some later request, far from the real cause.

## J. Security basics

### 46. BCrypt password and PIN hashing
- **Where:** `RootConfig.passwordEncoder()`; `UserService.register()` (`encode`) and `login()` (`matches`); `db/seed.sql`
- **What:** BCrypt is one-way, salted (same password → different hash each time) and deliberately slow, so a stolen table is expensive to crack. To check a login we hash the attempt and compare; the original is never stored or recovered. BCrypt reads only the first 72 bytes, hence `@Size(max = 72)`. A 4-digit PIN has only 10,000 values, so hashing slows an attacker down but can't make it strong; real systems also lock after a few wrong tries.
- **If removed (plain text):** One database leak exposes every password, and people reuse passwords on other sites.

### 47. Generic login error
- **Where:** `AuthController.login()`: "Invalid username or password"
- **What:** The same message whether the username or the password was wrong, so attackers can't use the login page to discover which usernames exist.
- **If removed ("No such user"):** Attackers first collect real usernames, then focus password guessing on them.

### 48. Session fixation protection: `changeSessionId()`
- **Where:** `AuthController.login()`
- **What:** After a successful login the browser gets a brand-new session id. If an attacker had planted a known session id in the victim's browser before login, that id is now worthless.
- **If removed:** An attacker who fixed the session id beforehand would share the victim's logged-in session.

### 49. Cookie-only session tracking
- **Where:** `WebAppInitializer.onStartup()`: `setSessionTrackingModes(EnumSet.of(SessionTrackingMode.COOKIE))`
- **What:** By default Tomcat may put the session id in the URL (`/dashboard;jsessionid=ABC`) when it's unsure the browser accepts cookies. We found this while testing Phase 2. Cookie-only keeps the id out of URLs.
- **If removed:** Session ids appear in URLs, which end up in browser history, server logs and `Referer` headers sent to other sites, and anyone who sees them can hijack the session.

### 50. Logout via POST + `session.invalidate()`
- **Where:** `AuthController.logout()`; the logout `<form method="post">` in `common/header.jspf`
- **What:** `invalidate()` destroys the session and its badge. POST (not a link) means an `<img src=".../logout">` on another site can't log you out. PayFlow has no CSRF tokens (that would need Spring Security, which is out of scope); for transfers, the PIN is what protects against forged requests.
- **If removed:** Without `invalidate()`, the "logged out" user's session stays valid on that browser.

## K. Web layer

### 51. `HttpSession` and the `SessionUser` badge
- **Where:** `dto/SessionUser.java`; set in `AuthController.login()`; read in `AuthInterceptor`, `HomeController`, `header.jspf` (`${sessionScope.loggedInUser}`)
- **What:** HTTP is stateless; the session is server-side memory tied to the browser by a cookie. We store a small immutable DTO (id, username, name, role), not the `User` entity, which would carry the password hash, go stale, and hold lazy proxies. `Serializable` lets Tomcat save sessions across a restart.
- **If removed (store the entity):** You'd keep the password hash in memory per user, and touching `user.getAccounts()` on a later request would throw `LazyInitializationException`.

### 52. `@SessionAttribute`
- **Where:** `HomeController.dashboard(@SessionAttribute(SessionUser.SESSION_KEY) SessionUser user, ...)`
- **What:** Spring reads the named attribute from the existing session and passes it in as a parameter: no `HttpSession` casting in the controller.
- **If removed (and the attribute missing):** If the interceptor weren't there, a missing attribute gives a 400 "Missing session attribute". That's why the interceptor (#53) runs first.

### 53. `HandlerInterceptor`: the login guard
- **Where:** `interceptor/AuthInterceptor.preHandle()`; registered in `WebConfig.addInterceptors()` with `.addPathPatterns("/**").excludePathPatterns("/login", "/register", "/static/**")`
- **What:** Runs after DispatcherServlet has picked a controller but before it is called. Returning `false` stops the request (after we send a redirect). `getSession(false)` checks without creating a session. One class protects every page, including pages added later.
- **If removed:** Anyone could open `/payflow/dashboard` without logging in, and every controller would have to repeat its own login check (and someone would forget one).

### 54. Form objects (command objects), never entities
- **Where:** `form/RegistrationForm.java`, `form/LoginForm.java`
- **What:** The form class has exactly the fields the page sends (including `confirmPassword`, `pin`), and the service copies only what it should into the entity. This blocks "mass assignment": extra request parameters can't set fields the page never offered.
- **If removed (bind `User` directly):** A crafted POST with `role=ADMIN` would make the new user an administrator, and the plain password would sit in a field meant for a hash.

### 55. Bean Validation: `@NotBlank`, `@Size`, `@Pattern`, `@Email`
- **Where:** annotations on `RegistrationForm` / `LoginForm` fields; provider = Hibernate Validator (`pom.xml`)
- **What:** Validation rules sit on the fields they protect. Hibernate Validator checks them and produces the messages. Tomcat supplies the Expression Language library it needs for messages; tests add `expressly` for the same job.
- **If removed:** Garbage reaches the service: empty usernames, `"abc"` as an email, a 2-digit PIN.

### 56. `@Valid` + `@ModelAttribute` + `BindingResult`
- **Where:** `AuthController.register(@Valid @ModelAttribute("registrationForm") RegistrationForm form, BindingResult bindingResult, ...)`
- **What:** `@ModelAttribute` fills the form object from request parameters. `@Valid` runs the validation. `BindingResult` collects the errors and **must come immediately after** the validated parameter. If errors exist, returning `"register"` shows the same form with the user's input and messages.
- **If removed:** Without `@Valid`, the annotations are ignored. Without `BindingResult` right after it, Spring throws an exception (400 Bad Request) instead of letting you re-show the form.

### 57. `rejectValue`: cross-field and business errors
- **Where:** `AuthController.register()`: password/PIN mismatch, plus `RegistrationException` (duplicate username/email)
- **What:** Some checks involve two fields or the database, so annotations can't do them. `rejectValue("confirmPassword", ...)` adds a message to that field in the same `BindingResult`, shown in the same place as the annotation errors.
- **If removed:** Mismatched passwords would be accepted. Duplicate usernames would reach the database's unique constraint and crash with a 500 instead of a friendly message.

### 58. Post/Redirect/Get + flash attributes
- **Where:** `AuthController.register()`, `login()`, `logout()`: `redirectAttributes.addFlashAttribute(...)` then `return "redirect:/..."`; shown in `common/header.jspf`
- **What:** After a successful POST we answer with a redirect, so the browser's last request is a harmless GET and refresh can't repeat the POST. A flash attribute survives exactly one redirect (Spring parks it in the session), then disappears.
- **If removed:** Pressing F5 after registering shows "Confirm form resubmission" and posts again. With money in Phase 3, that would mean paying twice.

### 59. Spring form tags
- **Where:** `register.jsp`, `login.jsp`: `<form:form modelAttribute=...>`, `<form:input path=...>`, `<form:password>`, `<form:errors>`, `cssErrorClass`
- **What:** Each tag binds to a field of the form object: it pre-fills the value after a failed submit, adds `is-invalid` when that field has an error, and prints its messages. `form:password` never re-displays what you typed.
- **If removed (plain HTML inputs):** You'd write the value and error-message plumbing by hand for every field, and after a validation error the user would have to retype everything.

### 60. Static include (`.jspf`)
- **Where:** `<%@ include file="/WEB-INF/views/common/header.jspf" %>` in every page
- **What:** Pastes the header and footer source into each page before compilation, so the navbar, flash messages and Bootstrap link are written once.
- **If removed:** Copy-paste of the layout into every page; one change to the navbar needs editing N files.

### 61. JSTL `c:choose`, `fmt:formatNumber`, `sessionScope`
- **Where:** `dashboard.jsp`, `common/header.jspf`
- **What:** `c:choose`/`c:when`/`c:otherwise` is if/else-if/else in a JSP. `fmt:formatNumber` prints `10000.00` as `10,000.00`. `sessionScope.loggedInUser` reads straight from the session.
- **If removed:** No branching for the admin (who has no account), and raw unformatted numbers.

## L. Testing

### 62. `@Transactional` tests roll back
- **Where:** `UserServiceTest`, `AuthControllerTest` (class annotation)
- **What:** Spring starts a transaction before each test and rolls it back after, so every test starts with an empty database and tests can't affect each other.
- **If removed:** A test that registers "alice" would leave her in the database, and the next test registering "alice" would fail with "username already taken".

### 63. Test context caching
- **Where:** both test classes use the identical `@SpringJUnitWebConfig(classes = { RootConfig.class, WebConfig.class })`
- **What:** Spring caches a started context by its configuration and reuses it for every test class with the same configuration, so Hibernate starts once instead of once per class.
- **If removed (different configs):** Each class boots its own Spring + Hibernate (slower), and two contexts would fight over the same in-memory H2 tables.

### 64. MockMvc with sessions and flash maps
- **Where:** `AuthControllerTest.registerThenLoginThenSeeDashboardThenLogout()`
- **What:** `result.getFlashMap()` reads flash messages; `getRequest().getSession(false)` gives the `MockHttpSession` holding the badge; `.session(session)` sends it with the next request, just like a browser sending its cookie.
- **If removed:** You could only test one request at a time, never a whole login journey.

---

# Phase 3: Transfer service, rules, locking, tests

### The journey of one "send money" request

```
POST /payflow/transfer (payeeVpa, amount, remark, pin)
  -> AuthInterceptor (logged in?)  -> TransferController.transfer(@Valid TransferForm)
       typing mistakes?  -> return "transfer" (same page, field errors)
  -> Spring proxy around TransferService: BEGIN transaction
  -> TransferService.transfer()
       load sender + payee (plain reads, no locks)
       check rules: amount > 0, PIN, not self, payee exists, balance, daily limit
         rule broken? -> TransactionLogService.recordFailure()   [REQUIRES_NEW: own COMMIT]
                      -> rethrow -> proxy ROLLS BACK -> GlobalExceptionHandler
                      -> flash "Payment failed: ..." -> redirect:/transfer
       sender.debit(); payee.credit()          (only in memory so far)
       accountDao.flush()  -> UPDATE accounts ... WHERE id=? AND version=?   (x2)
         0 rows updated?  -> ObjectOptimisticLockingFailureException
                          -> ROLLBACK -> GlobalExceptionHandler -> "please try again"
       transactionDao.save() -> INSERT INTO transactions (... 'SUCCESS' ...)
  -> proxy COMMITS: both balances + the record become permanent together
  -> flash "Sent ₹... Reference: PF..." -> redirect:/transfer
```

## M. Transactions and locking

### 65. `@Transactional`: all or nothing
- **Where:** `TransferService.transfer()`
- **What:** Spring wraps the bean in a proxy. The proxy starts a transaction before the method, commits if it returns, and rolls back if a `RuntimeException` escapes. The debit, the credit and the SUCCESS record either all happen or none do. Careful: by default *checked* exceptions do NOT cause a rollback (`rollbackFor` changes that); ours are all unchecked.
- **If removed:** With no transaction at all, Spring's shared `EntityManager` refuses to write ("No EntityManager with actual transaction available"). If instead the work were split into separately committed steps, or a failure were told not to roll back, a crash between the debit and the credit would leave money gone from one account and never arriving in the other. The Phase 3 experiment shows exactly that.

### 66. The proxy and the self-invocation trap
- **Where:** why `TransactionLogService` is a separate class from `TransferService`
- **What:** `@Transactional` only works when the call goes *through the proxy*, i.e. comes from another bean. A method calling another method of the same object (`this.recordFailure()`) skips the proxy, so its annotation is silently ignored.
- **If removed (recordFailure moved into TransferService):** `REQUIRES_NEW` would be ignored, the FAILED record would join the transfer's transaction, and it would be rolled back along with it, so failures would vanish without a trace.

### 67. `Propagation.REQUIRES_NEW`
- **Where:** `TransactionLogService.recordFailure()`
- **What:** "Pause the caller's transaction, run me in a brand-new one, commit it, then resume the caller." The FAILED record is committed before the transfer rolls back, so it survives. We pass ids, not entities, because the caller's entities belong to the paused persistence context.
- **If removed (default `REQUIRED`):** The record joins the transfer's transaction and is rolled back with it, so there's no audit trail of failed attempts.
- **Watch out:** The new transaction can't see the paused one's uncommitted data, and it waits for any row locks the paused one holds. That's why every rule is checked *before* anything is written (#73), and why tests of this method can't be `@Transactional` (#85).

### 68. `Propagation.REQUIRED` (the default)
- **Where:** every other `@Transactional` method; e.g. a `@Transactional` test calling `UserService.register()`
- **What:** "Join the transaction that is already running; start one only if there is none." That's why a test's rollback also undoes the service's work.
- **If removed:** Not applicable (it's the default); just know the name when asked about propagation types.

### 69. Managed entities and dirty checking
- **Where:** `TransferService.transfer()`, step 2: `sender.debit(amount); receiver.credit(amount);` with no `save()` call
- **What:** Entities loaded inside a transaction are *managed*: Hibernate remembers their original state and, at flush/commit, writes an UPDATE for every field that changed.
- **If removed (entities detached):** Changes to detached objects are just Java changes; nothing is written unless you `merge()` them.

### 70. `flush()`: when SQL actually runs
- **Where:** `AccountDao.flush()` called in `TransferService.transfer()`; the comment in `TransactionDaoImpl.save()`
- **What:** Hibernate normally delays UPDATEs until commit. `flush()` sends them now, inside the transaction (still undoable by a rollback). One exception: `persist()` with an `IDENTITY` id INSERTs immediately, because MySQL must hand out the id.
- **If removed:** The INSERT of the transaction row would run before the balance UPDATEs. On MySQL that lets two concurrent transfers deadlock (#72).

### 71. Optimistic locking in action
- **Where:** `Account.version` (`@Version`), `accountDao.flush()`, `GlobalExceptionHandler.handleConcurrentUpdate()`; proven by `TransferIntegrationTest.concurrentTransfersFromOneAccountNeverOverdraw()`
- **What:** Both transfers read version 0. The first `UPDATE ... WHERE version = 0` succeeds and sets version 1. The second matches 0 rows, so Hibernate throws `ObjectOptimisticLockingFailureException`, the transfer rolls back, and the user sees "please try again". *Optimistic* = assume conflicts are rare, detect them, retry. *Pessimistic* = lock the row when reading (`SELECT ... FOR UPDATE`, JPA `LockModeType.PESSIMISTIC_WRITE`) so others wait. That's safer for "hot" rows like a busy merchant's account, at the cost of waiting.
- **If removed:** Both transfers succeed from the same stale balance (a "lost update"). The payees receive 12,000 while the payer is debited only 6,000: money is created out of nothing.

### 72. Deadlocks and lock ordering
- **Where:** `PersistenceConfig`: `hibernate.order_updates=true`; `TransferService`: UPDATEs (flush) before INSERT
- **What:** A deadlock is two transactions each holding a lock the other needs. MySQL kills one of them. We avoid the two common causes: (1) A→B and B→A locking rows in opposite order, fixed by sorting UPDATEs by id; (2) the INSERT's foreign-key check taking a shared lock that both transactions then try to upgrade, fixed by doing the UPDATEs first. Any deadlock that still happens is a `ConcurrencyFailureException`, handled as "please try again".
- **If removed:** Simultaneous opposite payments could fail with "Deadlock found when trying to get lock" (MySQL error 1213).

### 73. Validate first, change later
- **Where:** `TransferService.transfer()`: the `try` block checks every rule before `debit`/`credit`
- **What:** All rule checks are pure reads, and InnoDB's plain reads take no row locks. So when a rule fails, the paused transaction holds no locks, and `recordFailure` (#67) can write freely.
- **If removed (debit first, check later):** The paused transaction would hold a lock on the sender's row, and the `REQUIRES_NEW` insert, which needs that row for its foreign-key check, would wait for a transaction that's waiting for it: the request hangs for MySQL's 50-second lock timeout.

## N. Business rules and design

### 74. Custom exception hierarchy
- **Where:** `exception/TransferException` (abstract parent) and `InsufficientBalanceException`, `InvalidPinException`, `DailyLimitExceededException`, `PayeeNotFoundException`, `SelfTransferException`, `InvalidAmountException`
- **What:** Each broken rule has a named type, which tests can assert on and which documents the rules. A shared parent lets one `catch` and one `@ExceptionHandler` deal with all of them. The message doubles as the user message and the saved `failure_reason`.
- **If removed (one generic exception):** Tests can't tell "wrong PIN" from "no money", and the code loses its self-documenting rule names.

### 75. Defence in depth
- **Where:** `TransferForm` (`@DecimalMin`, `@Digits`), `TransferService` (re-checks `amount > 0`), `schema.sql` (`CHECK (balance >= 0)`), `@Version`
- **What:** Several independent layers each stop bad money movements: the form catches typos, the service enforces rules even if called from elsewhere, and the database refuses negative balances even if the Java has a bug.
- **If removed (form only):** Any other caller of the service (a future REST API, a batch job) would skip the rules entirely.

### 76. Aggregate JPQL for the daily limit
- **Where:** `TransactionDaoImpl.sumSentByUserSince()`
- **What:** `SELECT COALESCE(SUM(t.amount), 0) ... WHERE t.fromAccount.user.id = :userId AND t.status = :status AND t.createdAt >= :since`. The path `t.fromAccount.user.id` makes Hibernate add the JOIN for us. `COALESCE` turns "no rows" (NULL) into 0. Only SUCCESS counts, so failed attempts don't use up the limit.
- **If removed (load all of today's transactions and add them up in Java):** Same answer, but it transfers every row over the network; the database can sum far faster.

### 77. BigDecimal arithmetic
- **Where:** `Account.debit()` / `credit()`, `TransferService` (`signum()`, `compareTo()`, `add()`, `subtract()`, `max()`), `TransferController` (`setScale(2)`)
- **What:** `BigDecimal` is immutable: `subtract` returns a NEW value, so `balance = balance.subtract(x)`. `signum()` gives -1/0/1 for the sign. `setScale(2)` pads `1500` to `1500.00`.
- **If removed (`balance.subtract(amount);` without assigning):** The result is thrown away and the balance never changes. It's a classic bug, and it compiles fine.

### 78. Unique reference id
- **Where:** `ReferenceIdGenerator.next()`; `UNIQUE` constraint on `transactions.reference_id`
- **What:** `"PF"` + 16 random hex characters from a UUID: about 18 quintillion possibilities, safe to generate on many servers without coordination. The unique constraint is the final guarantee.
- **If removed (using the database id as the reference):** It reveals how many transactions exist and lets people guess other customers' references.

## O. Web layer

### 79. `@ControllerAdvice` + `@ExceptionHandler`
- **Where:** `controller/GlobalExceptionHandler.java`
- **What:** A class that "advises" every controller. When a controller method throws, Spring looks for a matching `@ExceptionHandler` here (the most specific type wins) and lets it build the response. Ours add a flash message through `RedirectAttributes` and redirect, keeping Post/Redirect/Get even on failure.
- **If removed:** An exception escaping the controller becomes Tomcat's 500 error page with a stack trace, or every controller needs its own try/catch.

### 80. `MessageSource` and `typeMismatch`
- **Where:** `WebConfig.messageSource()`, `src/main/resources/messages.properties`
- **What:** When "abc" can't be converted to `BigDecimal`, Spring creates a field error with codes like `typeMismatch.amount` and `typeMismatch`, and looks them up in the `MessageSource`. The bean must be named `messageSource`.
- **If removed:** The user sees Spring's raw text: "Failed to convert property value of type 'java.lang.String' to required type 'java.math.BigDecimal'...".

### 81. Double-submit prevention
- **Where:** the `<script>` at the bottom of `transfer.jsp`
- **What:** Disables the Send button after the first click. Post/Redirect/Get already protects against refresh; this protects against impatient double-clicks. Real payment systems also send an *idempotency key* (a unique token per payment form) so the server can ignore a repeated request.
- **If removed:** A double-click sends two POSTs, which means two separate payments.

## P. Testing

### 82. Unit test vs integration test
- **Where:** `TransferServiceTest` (unit) vs `TransferIntegrationTest` and `TransferControllerTest` (integration)
- **What:** A unit test checks one class alone, with fakes for everything around it: milliseconds, no database. An integration test runs the real pieces together (Spring, Hibernate, H2, transactions): slower, but it proves things like rollback and locking that a unit test can't.
- **If removed (unit tests only):** Rollback, REQUIRES_NEW and @Version are never actually tested, and they're the parts most likely to be wrong.

### 83. Mockito
- **Where:** `TransferServiceTest`: `@ExtendWith(MockitoExtension.class)`, `@Mock`, `when(...).thenReturn(...)`, `verify(...)`, `never()`, `ArgumentCaptor`, `any()` / `eq()` / `contains()`
- **What:** `@Mock` creates a fake object whose methods return defaults (null, 0, empty `Optional`) until stubbed with `when`. `verify` asserts a method *was* (or with `never()`, wasn't) called. `ArgumentCaptor` grabs the argument for closer checks. Mockito's strict mode fails a test that stubs something it never uses, which keeps tests honest.
- **If removed:** Testing the rules would need a database, users and accounts for every case: slow and fragile.

### 84. Mockito as a Java agent (build configuration)
- **Where:** `pom.xml`: `maven-dependency-plugin` (`properties` goal) and surefire `<argLine>-javaagent:${org.mockito:mockito-core:jar} -Xshare:off</argLine>`
- **What:** Mockito changes classes at runtime using a Java agent. Newer JDKs warn when an agent attaches itself mid-run, so we load it at JVM start, as Mockito's documentation recommends.
- **If removed:** Tests still pass today but print warnings, and future JDKs may refuse the self-attach entirely.

### 85. Non-transactional integration tests with cleanup
- **Where:** `TransferIntegrationTest`, `TransferControllerTest` (`@AfterEach cleanUp()` with `JdbcTemplate`)
- **What:** These tests need real commits: separate threads and the `REQUIRES_NEW` record can't see a test transaction's uncommitted users. So they commit for real and delete the rows afterwards.
- **If removed (`@Transactional` on the class):** `recordFailure` can't see the uncommitted accounts, and the concurrent threads can't see the test's data. Tests fail for reasons unrelated to the code.

### 86. Concurrency testing
- **Where:** `TransferIntegrationTest.concurrentTransfersFromOneAccountNeverOverdraw()`: `ExecutorService`, `CountDownLatch`, `Future`, `@RepeatedTest(5)`
- **What:** Two threads wait at a latch (`startSignal`) and are released together, so both read the balance before either writes. The test asserts what must ALWAYS be true (one success, balance never below zero, total money unchanged), whichever thread wins. It's repeated because timing varies; the printed output showed a real `@Version` collision in every round.
- **If removed:** "Two payments at once" would only ever be tested by luck in production.

---

# Phase 4: Dashboard, history, pagination, CSV

### The journey of a history request

```
GET /payflow/history?from=2026-11-01&to=2026-11-21&page=1
  -> AuthInterceptor -> HistoryController.history(@ModelAttribute HistoryFilter, BindingResult)
       "abc" as a date?   -> typeMismatch -> page shows "Enter a valid date", no query
       from > to?         -> rejectValue("to") -> page shows the error, no query
  -> HistoryService.getHistoryPage()   @Transactional(readOnly = true)
       1. countHistory()  SELECT COUNT(t) FROM Transaction t JOIN ... LEFT JOIN ... WHERE ...
       2. findHistory()   SELECT new TransactionView(...) ... ORDER BY t.createdAt DESC
                          setFirstResult(10).setMaxResults(10)  ->  SQL: LIMIT 10 OFFSET 10
  -> PageResult (10 rows + "page 2 of 7") -> history.jsp -> transactions-table.jspf
```

## Q. Queries

### 87. Explicit JPQL joins: `JOIN` vs `LEFT JOIN`
- **Where:** `TransactionDaoImpl.HISTORY_FROM`: `FROM Transaction t JOIN t.fromAccount f LEFT JOIN t.toAccount p`
- **What:** A join walks a relationship and gives the other side an alias (`f`, `p`) for use in SELECT and WHERE. `JOIN` (inner) keeps only rows where the related row exists. `LEFT JOIN` keeps the row anyway and fills the other side with NULL.
- **If removed (`JOIN t.toAccount p`):** Failed attempts to an unknown VPA have no payee, so an inner join silently drops them from the history. (Phase 4 experiment.)

### 88. Constructor expression (DTO projection)
- **Where:** `TransactionDaoImpl.findHistory()`: `SELECT new com.payflow.dto.TransactionView(t.id, ..., f.vpa, p.vpa, ...)`; `dto/TransactionView.java`
- **What:** Instead of entities, Hibernate calls this constructor once per row with exactly the columns asked for. The result is plain read-only data: no lazy proxies, no dirty checking, and only the needed columns travel from MySQL. The parameter order and types must match the SELECT list.
- **If removed (return `Transaction` entities to the JSP):** `${tx.fromAccount.vpa}` would throw `LazyInitializationException` after the transaction closes. "Fixing" it with EAGER fetching would load whole accounts for every row.

### 89. The N+1 query problem (and `JOIN FETCH`, the other cure)
- **Where:** avoided by #88; the alternative would be `SELECT t FROM Transaction t JOIN FETCH t.fromAccount LEFT JOIN FETCH t.toAccount ...`
- **What:** "N+1" = 1 query for the list plus 1 extra query per row to load a lazy relation: 10 rows means 11 queries, 1,000 rows means 1,001. A projection (#88) or `JOIN FETCH` loads everything in ONE query. `JOIN FETCH` returns managed entities; a projection returns lightweight DTOs, which suit read-only screens.
- **If removed:** Pages get slower as history grows, while every single query still looks "fast" in the logs.

### 90. Pagination: `setFirstResult` / `setMaxResults` + COUNT
- **Where:** `TransactionDaoImpl.findHistory()` / `countHistory()`; `HistoryService.getHistoryPage()`; `dto/PageResult.java`
- **What:** `setFirstResult(page × 10).setMaxResults(10)` becomes `LIMIT 10 OFFSET 20` in MySQL, so the database sends one page only. A second `COUNT` query gives the total for "Page 3 of 7". `ORDER BY createdAt DESC, id DESC` makes the order stable: two rows from the same second always come out in the same order, so none repeats or goes missing between pages. A hand-typed `?page=99` is clamped to the last page.
- **If removed (load everything, show 10 in the JSP):** Every page view transfers the whole history; after a year of payments the page takes seconds and uses lots of memory.

### 91. Dynamic JPQL, built safely
- **Where:** `TransactionDaoImpl.dateConditions()` and `setHistoryParameters()`
- **What:** The dashboard needs no date bounds, but the history page does. We append only *fixed* text (`" AND t.createdAt >= :from"`) and always pass the values as parameters. Same query family, still injection-proof.
- **If removed (concatenating the dates into the string):** Today the dates are `LocalDate`s and harmless, but the habit of gluing input into queries is exactly how SQL injection starts.

### 92. Half-open date ranges
- **Where:** `HistoryService.getHistoryPage()`: `from.atStartOfDay()` … `to.plusDays(1).atStartOfDay()`, with `>=` and `<`
- **What:** The user picks whole days, both inclusive. "To 21 Nov" must include 21 Nov 23:59:59.999, so we ask for `createdAt < 22 Nov 00:00`. A half-open range `[start, end)` has no gaps and no double counting.
- **If removed (`createdAt <= 21 Nov 00:00`):** Everything after midnight on the last day disappears, so the last day of every statement would be missing. `HistoryServiceTest.dateFilterUsesInclusiveDays()` guards this.

### 93. Privacy rules inside the query
- **Where:** `TransactionDaoImpl.HISTORY_OWNER`: `f.id = :accountId OR (p.id = :accountId AND t.status = :success)`
- **What:** You see everything you sent, including your failed attempts, but only *successful* payments you received. Someone else's failed attempt to pay you (wrong PIN, no balance) is their business.
- **If removed (`OR p.id = :accountId`):** Your history would list strangers' failed attempts, revealing that they had a wrong PIN or too little money.

## R. Web layer

### 94. GET form + `@ModelAttribute` binding for a filter
- **Where:** `history.jsp` (`<form:form method="get">`), `HistoryController.history(@ModelAttribute("filter") HistoryFilter filter, BindingResult bindingResult, ...)`, `form/HistoryFilter.java`
- **What:** Filtering only reads, so it's a GET: the values travel as `?from=...&to=...&page=...`, and the URL can be bookmarked, refreshed and reused for the CSV link. Spring binds query parameters to the filter object just as it binds POSTed forms. `BindingResult` catches conversion errors even without `@Valid`.
- **If removed (POST for the filter):** Refresh gives "Confirm form resubmission", pages can't be bookmarked, and the "Older" link couldn't carry the filter.

### 95. `@DateTimeFormat` and the conversion service
- **Where:** `HistoryFilter.from` / `to`: `@DateTimeFormat(iso = DateTimeFormat.ISO.DATE)`
- **What:** Tells Spring's conversion service how to turn the text `2026-11-21` into a `LocalDate` and back. That's also how `<form:input type="date">` gets its value. An unparseable value becomes a `typeMismatch` field error ("Enter a valid date", from `messages.properties`).
- **If removed:** Spring wouldn't know the date format: `?from=2026-11-21` fails to bind and the filter never works.

### 96. `c:url` + `c:param`
- **Where:** `history.jsp`: the Previous/Next links and the CSV link
- **What:** Builds a URL with the context path and properly URL-encoded parameters, so the paging links carry the current filter along.
- **If removed (hand-written `href="history?page=2"`):** Clicking "Older" would lose the date range and jump back to the last 30 days.

### 97. Writing a file to the response
- **Where:** `HistoryController.exportCsv(..., HttpServletResponse response)` returns `void`
- **What:** When a handler takes the `HttpServletResponse` and returns `void`, Spring assumes it wrote the response itself and renders no view. We set:
  - `Content-Type: text/csv` and UTF-8;
  - `Content-Disposition: attachment; filename="..."` so the browser downloads the file;
  - `Cache-Control: no-store` because it's a bank statement.

  Bad input returns `sendError(400)`.
- **If removed (no `Content-Disposition`):** Many browsers would display the CSV as text in the tab instead of saving it.

### 98. CSV format, CSV injection and the BOM
- **Where:** `util/CsvUtils.field()`, `HistoryService.writeCsv()`, `writer.write(BYTE_ORDER_MARK)` in `HistoryController`
- **What:** RFC 4180 rules: a field containing a comma, quote or newline is wrapped in quotes, with inner quotes doubled; lines end in `\r\n`. *CSV injection*: Excel runs any cell starting with `= + - @` as a formula, so a remark like `=HYPERLINK("http://evil", "Click")` becomes a live link on the customer's PC; a leading `'` makes it plain text. The *BOM* (bytes `EF BB BF`) tells Excel the file is UTF-8, so ₹ and accented names display correctly.
- **If removed:** A remark "Rent, November" splits into two columns, attacker-written remarks execute as formulas, and Excel shows ₹ as `â‚¹`.

### 99. A reusable JSP fragment with "parameters"
- **Where:** `common/transactions-table.jspf`, included by `dashboard.jsp` and `history.jsp`; `<c:set var="transactions" value="${page.content}"/>`
- **What:** One table, two pages. A static include can't take arguments, so the including page sets agreed-upon variables (`transactions`, `account`) first. The fragment also shows EL's ternary (`${failed ? 'text-muted' : ...}`) and enum comparison (`tx.status eq 'FAILED'`).
- **If removed:** Two copies of the table drift apart; a fix in one is forgotten in the other.

### 100. Utility class and an export cap
- **Where:** `CsvUtils` (`final` class, `private` constructor, `static` methods); `HistoryService.MAX_EXPORT_ROWS`
- **What:** `final` + private constructor = "nobody can create or extend this; just call its static methods". The 10,000-row cap stops one huge export from pulling millions of rows into memory.
- **If removed (no cap):** One user exporting ten years of history could slow the server for everyone.

## S. Testing

### 101. Back-dating rows to test date filters
- **Where:** `HistoryServiceTest.dateFilterUsesInclusiveDays()`: `jdbc.update("UPDATE transactions SET created_at = ? ...", longAgo)`
- **What:** `@PrePersist` always stamps "now", so the test edits the timestamp directly with `JdbcTemplate`, even putting it at 23:59:30, to prove the last day of a range is fully included.
- **If removed:** The date filter is never tested across days, and an off-by-one bug at midnight would go unnoticed.

### 102. Testing a download with MockMvc
- **Where:** `HistoryControllerTest.csvExportIsADownloadWithTheFilteredRows()`
- **What:** `MockHttpServletResponse` exposes the status, headers and body. `getContentAsString(StandardCharsets.UTF_8)` reads the body as UTF-8 so the BOM and ₹ compare correctly.
- **If removed:** Header mistakes (a missing `attachment`) only show up when someone clicks the button in a browser.

---

# Phase 5: Admin, error handling, documentation

> For a step-by-step trace of one payment through every layer, see
> [REQUEST_FLOW.md](REQUEST_FLOW.md).

## T. Admin and access control

### 103. Role check with a second interceptor
- **Where:** `interceptor/AdminInterceptor.preHandle()`; registered in `WebConfig.addInterceptors()` for `/admin/**`
- **What:** Interceptors run in the order they are registered. `AuthInterceptor` first answers "is anyone logged in?" (no means redirect to login). `AdminInterceptor` then answers "is it an admin?" (no means `AccessDeniedException`). An exception thrown in `preHandle` goes to the same `@ControllerAdvice` as controller exceptions, so it gets the same 403 page.
- **If removed:** Any logged-in user who typed `/payflow/admin/transactions` would see every customer's transactions and could flag them. Hiding the menu link is not security.

### 104. `@RequestMapping` on the class: a URL prefix
- **Where:** `AdminController`: `@RequestMapping("/admin")` + `@GetMapping("/transactions")` = `/admin/transactions`
- **What:** The class-level mapping is put in front of every method mapping, so all admin URLs share one prefix. That's also what makes the `/admin/**` interceptor pattern line up with them.
- **If removed:** Each method would have to repeat `/admin/`, and a forgotten prefix would put a page outside the interceptor's protection.

### 105. `@PathVariable` and `@RequestParam`
- **Where:** `AdminController.setFlagged(@PathVariable Long id, @RequestParam boolean flagged, ...)` for `POST /admin/transactions/42/flag` with `flagged=true`
- **What:** `@PathVariable` takes a value from the URL path (the `42`); it's the natural way to point at one record. `@RequestParam` takes a single request parameter and is *required* by default. Both match by parameter name, thanks to the `-parameters` compiler flag (#4).
- **If removed / wrong input:** `/admin/transactions/abc/flag` gives a 400 because "abc" isn't a `Long`, and a missing `flagged` also gives a 400. `ErrorHandlingTest` checks both.

### 106. `addAttribute` vs `addFlashAttribute`
- **Where:** `AdminController.setFlagged()`
- **What:** `addFlashAttribute("success", ...)` is hidden in the session and shown once after the redirect. `addAttribute("from", ...)` becomes part of the redirect URL (`?from=...&to=...&page=0`), so the admin returns to the same filtered page. Spring also uses those URL parameters to deliver the flash message only to that exact target.
- **If removed (no `addAttribute`):** After every flag click, the admin is thrown back to page 1 with the default filter.

### 107. `form:checkbox` and its hidden `_` field
- **Where:** `admin/transactions.jsp`: `<form:checkbox path="flaggedOnly"/>`
- **What:** Browsers send nothing for an unticked checkbox. Spring's tag adds a hidden `_flaggedOnly` field, so when only the marker arrives, Spring knows the box was shown and unticked, and sets `false`.
- **If removed (plain checkbox):** Here it would still work by luck: each request builds a fresh filter whose `flaggedOnly` starts as `false`. But for a field that defaults to `true`, or a form object kept in the session, unticking would send nothing and the value would never change. The marker makes "unticked" an explicit `false`.

### 108. Changing data needs POST, never a link
- **Where:** the small `<form method="post">` per row in `admin/transactions.jsp`
- **What:** GET must be safe to repeat and safe for browsers to prefetch, so anything that changes data (flagging, logout, payments) uses POST.
- **If removed (`<a href=".../flag?flagged=true">`):** A browser prefetch, a crawler, or an `<img src=...>` on another site could flag transactions without anyone clicking.

### 109. Updating one field: dirty checking again
- **Where:** `AdminService.setFlagged()`: `findById` → `transaction.setFlagged(flagged)` with no `save()`
- **What:** The loaded `Transaction` is managed inside `@Transactional`, so changing the field is enough: Hibernate writes the UPDATE at commit. An unknown id throws `NotFoundException`, which the advice turns into a 404 page.
- **If removed (`@Transactional`):** There's no transaction, so the entity is detached the moment it's loaded, and the change is never saved.

### 110. Form inheritance and logic in the form object
- **Where:** `AdminTransactionFilter extends HistoryFilter`; `HistoryFilter.applyDefaultsAndValidate(BindingResult)`
- **What:** Three pages (user history, admin list, daily totals) need "default to the last 30 days, check from ≤ to". That logic lives once, in the filter, and the admin filter just adds `flaggedOnly`.
- **If removed:** Three copies of the same date checks would slowly drift apart.

## U. SQL: GROUP BY

### 111. `GROUP BY` with `COUNT` and `SUM`
- **Where:** `TransactionDaoImpl.dailyTotals()`; `dto/DailyTotal.java`; page `admin/daily-totals.jsp`
- **What:** `GROUP BY CAST(t.createdAt AS LocalDate)` puts all rows of the same day into one group; `COUNT(t)` and `SUM(t.amount)` are then calculated per group, giving one result row per day. `WHERE t.status = SUCCESS` filters rows *before* grouping (failed attempts aren't money moved). MySQL's default `ONLY_FULL_GROUP_BY` mode requires every selected non-aggregate expression to appear in `GROUP BY`; ours is the same `CAST`, so it's accepted.
- **If removed (load every transaction and add them up in Java):** Same numbers, but a month of data means sending hundreds of thousands of rows instead of 30.

### 112. `CAST(... AS LocalDate)`: a Hibernate HQL extension
- **Where:** same query
- **What:** Cuts the time off a timestamp (21 Nov 21:45 → 21 Nov). Standard JPQL 3.1 has no such cast; Hibernate's HQL (a superset of JPQL) does, and turns it into `cast(created_at as date)` for MySQL or H2. Worth knowing: this query ties the DAO to Hibernate.
- **If removed (grouping by `t.createdAt` itself):** Every transaction has its own timestamp, so every "group" would contain one row: no daily totals at all.

### 113. `WHERE` vs `HAVING`
- **Where:** concept only (`dailyTotals` uses `WHERE`)
- **What:** `WHERE` filters individual rows *before* grouping; `HAVING` filters whole groups *after*. Example: "days with more than ₹1,00,000 moved" would be `... GROUP BY day HAVING SUM(t.amount) > 100000`.
- **If removed:** Not applicable; know the difference, it's the classic GROUP BY question.

### 114. Java streams for the grand total
- **Where:** `AdminController.dailyTotals()`: `mapToLong(DailyTotal::getTransferCount).sum()` and `map(DailyTotal::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add)`
- **What:** The daily rows are already small, so the footer total is added up in Java. `reduce` starts at zero and adds each `BigDecimal` in turn (remember `BigDecimal` is immutable, #77).
- **If removed:** No "Total" footer row; or a second database query just for it.

## V. Error handling polish

### 115. How Spring chooses an `@ExceptionHandler`
- **Where:** `GlobalExceptionHandler`: handlers for `TransferException`, `ConcurrencyFailureException`, `AccessDeniedException`, `NotFoundException`, and `Exception` (catch-all)
- **What:** For a thrown exception, Spring picks the handler whose declared type is the *closest* match in the class hierarchy. `InvalidPinException` → `TransferException` handler, even though `Exception` also matches. The catch-all is used only when nothing more specific fits.
- **If removed (catch-all only):** Every error, from wrong PIN to bug, would look the same to the user.

### 116. Correct HTTP status codes
- **Where:** `GlobalExceptionHandler.errorPage()`: `modelAndView.setStatus(status)`; view `error.jsp`
- **What:** 400 = bad input (`abc` as an id, missing parameter); 403 = logged in but not allowed; 404 = no such page or record; 405 = wrong HTTP method (GET on `/logout`); 500 = our bug. Browsers, monitoring tools and search engines all rely on the status, not on the page text.
- **If removed (always 200):** A broken page "succeeds": monitoring sees no errors, and search engines index error pages as real content.

### 117. `ErrorResponse`: Spring's own web errors
- **Where:** `GlobalExceptionHandler.handleAnythingElse()`: `if (ex instanceof ErrorResponse errorResponse)`
- **What:** Since Spring 6, the framework's web exceptions carry their status: `NoHandlerFoundException` (404, unknown URL; Spring 6.1+ throws it by default instead of a bare `sendError`), `HttpRequestMethodNotSupportedException` (405), `MissingServletRequestParameterException` (400). We reuse that status instead of mapping each one by hand. `TypeMismatchException` (a bad path variable) is handled next to it as a 400.
- **If removed:** The catch-all would turn a mistyped URL into a "500 Something went wrong", blaming the server for the user's typo.

### 118. Log the details, show a calm message
- **Where:** `GlobalExceptionHandler.LOG` (`java.util.logging.Logger`), `LOG.log(Level.SEVERE, ..., ex)`
- **What:** The developer needs the full stack trace (in Tomcat's console and log files); the customer needs "Something went wrong, please try again". A stack trace on screen reveals class names, library versions and SQL to attackers. `java.util.logging` is built into the JDK, so no extra library is needed.
- **If removed (no logging):** The error page appears but nobody can find out why. If you instead show the stack trace, you leak internals.

### 119. What `@ControllerAdvice` cannot catch
- **Where:** a known limitation (see README)
- **What:** The advice only handles exceptions that pass through DispatcherServlet *before* the response is sent: controllers, interceptors, argument binding. An error while a JSP is already writing HTML, or a request that never reaches Spring (e.g. `/payflow/WEB-INF/...`), gets Tomcat's own error page. A `web.xml` `<error-page>` would cover those, but this project uses no web.xml.
- **If removed:** Not applicable; know the boundary.

### 120. `Cache-Control: no-store` on logged-in pages
- **Where:** `AuthInterceptor.preHandle()` and the CSV download in `HistoryController`
- **What:** Tells the browser not to keep a copy of the page. After logout, pressing Back makes a fresh request, which the interceptor redirects to login, instead of showing the cached balance.
- **If removed:** On a shared computer, the next person presses Back after logout and sees the previous user's balance and history.

## W. Testing

### 121. Testing roles with a fabricated session badge
- **Where:** `AdminControllerTest.setUp()` and `ErrorHandlingTest.setUp()`: `new SessionUser(999L, "admin", ..., Role.ADMIN)` in a `MockHttpSession`
- **What:** The interceptors only read the session badge, so a test can "be" an admin without an admin row in H2. The same test file also proves the reverse: alice's real badge gets a 403.
- **If removed:** Every admin test would first need database setup and a real login, just to reach the page.

### 122. Asserting error pages and redirects
- **Where:** `ErrorHandlingTest.assertErrorPage()`; `AdminControllerTest.adminCanFlagAndUnflagAndFilterByFlag()`
- **What:** Checks three things per error: the HTTP status, the view name (`error`), and the status shown on the page. The flag test also checks the exact redirect URL, which proves the filter is kept.
- **If removed:** A future change could quietly turn 404s into 500s, or lose the filter after flagging, and nobody would notice until users complain.
