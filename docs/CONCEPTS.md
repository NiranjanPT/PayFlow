# PayFlow: Concepts

Every concept used in the project, where it lives, what it means in plain
words, and what breaks without it. Updated after each phase.

---

# Phase 1: Skeleton, configuration, database connection

### The journey of one request in Phase 1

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
- **If removed / mapped wrongly:** No mapping = nothing handled, 404 everywhere. Mapping to `"/*"` instead of `"/"` makes DispatcherServlet also catch the internal forward to `home.jsp`, which it cannot map, giving a 404 instead of the page.

### 8. Two contexts: root vs servlet (parent and child)
- **Where:** `WebAppInitializer.getRootConfigClasses()` returns `RootConfig`; `getServletConfigClasses()` returns `WebConfig`
- **What:** The root context holds the "back office" (services, DAOs, DataSource, transactions). The servlet context holds the "front desk" (controllers, view resolver). The child (web) can use beans from the parent, but the parent can never see controllers.
- **If removed:** If `getRootConfigClasses()` returned `null`, there would be no `DatabaseInfoService` or `DataSource`. Startup fails with `NoSuchBeanDefinitionException` when Spring tries to build `HomeController`.

### 9. Servlet Filter (CharacterEncodingFilter)
- **Where:** `WebAppInitializer.getServletFilters()`
- **What:** A filter runs before the DispatcherServlet on every request, like a security guard at the door. This one forces UTF-8 for reading form data and writing pages.
- **If removed:** Tomcat reads POSTed form data as ISO-8859-1, so a name like "Zoë" or the "₹" sign arrives garbled.

### 10. @Configuration and @Bean
- **Where:** `config/PersistenceConfig.java`: methods `dataSource()`, `entityManagerFactory()`, `transactionManager()`
- **What:** `@Configuration` marks a class as Spring setup written in Java. Each `@Bean` method returns an object that Spring creates once (a singleton), stores, and hands to whoever needs it.
- **If removed:** Without `@Bean` on `dataSource()`, there is no DataSource. `entityManagerFactory(DataSource dataSource)` cannot be called, and startup fails with `NoSuchBeanDefinitionException`.

### 11. @ComponentScan and stereotype annotations (@Controller, @Service)
- **Where:** `RootConfig` scans `com.payflow.service` and `com.payflow.dao`; `WebConfig` scans `com.payflow.controller`. `HomeController` has `@Controller`; `DatabaseInfoService` has `@Service`.
- **What:** Spring searches those packages for classes with stereotype annotations and creates a bean for each one automatically, so we don't write a `@Bean` method per class.
- **If removed:** Remove the scan in `RootConfig` (or `@Service`) and `DatabaseInfoService` is never created: `NoSuchBeanDefinitionException` at startup. Remove `@Controller` and `GET /` returns 404.

### 12. @Import
- **Where:** `RootConfig`, `@Import(PersistenceConfig.class)`
- **What:** Pulls another configuration class into this one, so the root context = `RootConfig` + `PersistenceConfig`. It keeps database setup in its own file.
- **If removed:** `PersistenceConfig` is not loaded, so there's no DataSource. `DatabaseInfoService`'s constructor cannot be satisfied and startup fails.

### 13. Dependency Injection (constructor injection) and the IoC container
- **Where:** `HomeController(DatabaseInfoService)`, `DatabaseInfoService(DataSource)`, `PersistenceConfig(Environment)`
- **What:** Classes don't create their own helpers with `new`; they list them in the constructor and Spring (the IoC container) passes them in. "Inversion of Control" = Spring, not your code, controls object creation. With one constructor, `@Autowired` is optional. Fields can be `final`, and tests can pass in a fake.
- **If removed:** If `HomeController` did `new DatabaseInfoService(null)` itself, it would get no DataSource: a `NullPointerException` on the first request, and no way to swap in a test double.

## C. Web layer (Spring MVC)

### 14. @EnableWebMvc and WebMvcConfigurer
- **Where:** `config/WebConfig.java`, class annotations and `implements WebMvcConfigurer`
- **What:** `@EnableWebMvc` switches on Spring MVC's full setup (handler mappings, data binding, validation support). `WebMvcConfigurer` gives us hook methods to customise it, such as view resolvers and static files.
- **If removed:** DispatcherServlet falls back to bare defaults and silently ignores our `configureViewResolvers` and `addResourceHandlers`. `"home"` no longer maps to `/WEB-INF/views/home.jsp`, and the CSS returns 404.

### 15. @GetMapping and Model
- **Where:** `HomeController.home(Model model)`
- **What:** `@GetMapping("/")` says "call this method for GET requests to `/`". The `Model` is a bag of data handed to the view; `model.addAttribute("database", ...)` makes `${database}` available in the JSP.
- **If removed:** Without `@GetMapping`, the URL returns 404. Without `addAttribute`, the page shows an empty value where the database name should be.

### 16. ViewResolver and logical view names
- **Where:** `WebConfig.configureViewResolvers()` with `registry.jsp("/WEB-INF/views/", ".jsp")`; `HomeController.home()` returns `"home"`
- **What:** Controllers return a short logical name, not a file path. The resolver adds prefix + suffix: `"home"` becomes `/WEB-INF/views/home.jsp`. You can move or rename the views folder in one place.
- **If removed:** The controller's `"home"` is not turned into a JSP path, so the request fails (404 or a forward loop) instead of showing the page.

### 17. Static resource handler
- **Where:** `WebConfig.addResourceHandlers()`, `/static/**` maps to `src/main/webapp/static/`
- **What:** Because DispatcherServlet receives every URL, we must tell it which URLs are plain files (CSS, images) to send back as-is.
- **If removed:** `/payflow/static/css/payflow.css` returns 404 and the page loses its custom style (Bootstrap from the CDN still loads).

## D. Views (JSP + JSTL)

### 18. JSPs inside WEB-INF
- **Where:** `src/main/webapp/WEB-INF/views/home.jsp`
- **What:** Browsers can never request files under `WEB-INF` directly; only a server-side forward can reach them. Every page therefore has to go through a controller.
- **If removed (JSP moved outside WEB-INF):** Anyone could open `/payflow/views/home.jsp` directly, skip the controller (the page shows an empty database value), and in Phase 2 skip the login interceptor too.

### 19. JSTL and Expression Language: `<c:out>`, `<c:url>`, `${...}`
- **Where:** `home.jsp`: `<%@ taglib prefix="c" uri="jakarta.tags.core" %>`, `<c:out value="${database}"/>`, `<c:url value='/static/css/payflow.css'/>`
- **What:** `${database}` (EL) reads a model attribute. `<c:out>` prints it with HTML escaping, so `<script>` shows as text and never runs. `<c:url>` adds the context path `/payflow` in front of links.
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
- **Where:** `DatabaseInfoService.describeDatabase()`
- **What:** `dataSource.getConnection()` borrows a connection from the pool; `getMetaData()` asks the database who it is ("MySQL 9.2.0"). `try (...)` calls `close()` automatically, and for a pooled connection `close()` means "give it back to the pool".
- **If removed (no try-with-resources):** Each page view keeps one connection forever. After 10 views the pool is empty, and the 11th request waits 30 s and fails with "Connection is not available, request timed out". (This is the Phase 1 experiment.)

## F. Testing

### 26. Spring TestContext: @SpringJUnitWebConfig
- **Where:** `src/test/java/com/payflow/controller/HomeControllerTest.java`, class annotation
- **What:** Starts the real Spring contexts (`RootConfig` + `WebConfig`) inside JUnit 5, with a mock servlet environment instead of Tomcat. Combines `@ExtendWith(SpringExtension.class)`, `@ContextConfiguration` and `@WebAppConfiguration`.
- **If removed:** `@Autowired WebApplicationContext` stays `null`, so the test throws `NullPointerException`. Without the web part, `@EnableWebMvc` cannot start (it needs a ServletContext).

### 27. MockMvc
- **Where:** `HomeControllerTest.setUp()` and `homePageShowsConnectedDatabase()`
- **What:** Sends a fake HTTP request through the real DispatcherServlet in milliseconds, without starting Tomcat. We check the status, the view name, the forwarded JSP path and the model. It doesn't render the JSP itself.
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
