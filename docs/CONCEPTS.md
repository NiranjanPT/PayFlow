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
