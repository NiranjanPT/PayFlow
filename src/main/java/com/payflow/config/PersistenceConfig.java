package com.payflow.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.persistence.EntityManagerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.PropertySource;
import org.springframework.core.env.Environment;
import org.springframework.dao.annotation.PersistenceExceptionTranslationPostProcessor;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import javax.sql.DataSource;
import java.util.Properties;

/**
 * Database wiring: connection pool -> Hibernate (JPA) -> transaction manager.
 *
 * db.properties is NOT packaged into the WAR (it holds the password). The
 * settings are looked up here, the LATER file winning when a key is in several:
 *   1. %CATALINA_BASE%\conf\payflow-db.properties  (standalone Tomcat)
 *   2. src/main/resources/db.properties of the project (mvn cargo:run)
 *   3. db.properties in the project folder            (mvn cargo:run)
 * Setting PAYFLOW_CONFIG to a file's full path replaces 2 and 3 with that file.
 * Environment variables (DB_URL, DB_USERNAME, DB_PASSWORD) beat all files.
 * Cargo passes the project folder as the system property payflow.project-dir
 * (see pom.xml). Tests use payflow-test.properties instead.
 */
@Configuration
@EnableTransactionManagement
@PropertySource(value = {
        "file:${catalina.base:.}/conf/payflow-db.properties",
        "file:${payflow.config:${payflow.project-dir:.}/src/main/resources/db.properties}",
        "file:${payflow.config:${payflow.project-dir:.}/db.properties}"
}, ignoreResourceNotFound = true)
public class PersistenceConfig {

    private final Environment env;

    public PersistenceConfig(Environment env) {
        this.env = env;
    }

    /** A pool of ready-made database connections, reused across requests. */
    @Bean
    public DataSource dataSource() {
        if (!env.containsProperty("db.url")) {
            // Without this, Spring only says "Required key 'db.url' not found",
            // and every page of the app returns 404.
            throw new IllegalStateException("PayFlow found no database settings (db.url). Looked in: "
                    + "environment variable DB_URL; "
                    + env.resolvePlaceholders("${catalina.base:.}/conf/payflow-db.properties") + "; "
                    + env.resolvePlaceholders("${payflow.config:${payflow.project-dir:.}/src/main/resources/db.properties}") + "; "
                    + env.resolvePlaceholders("${payflow.config:${payflow.project-dir:.}/db.properties}")
                    + ". Copy src/main/resources/db.properties.example to one of these files (see README step 4).");
        }
        HikariConfig config = new HikariConfig();
        config.setPoolName("PayFlowPool");
        config.setDriverClassName(env.getProperty("db.driver", "com.mysql.cj.jdbc.Driver"));
        config.setJdbcUrl(env.getRequiredProperty("db.url"));
        config.setUsername(env.getRequiredProperty("db.username"));
        config.setPassword(env.getRequiredProperty("db.password"));
        config.setMaximumPoolSize(env.getProperty("db.pool.max-size", Integer.class, 10));
        // Spring calls close() on this bean at shutdown, which closes the pool.
        return new HikariDataSource(config);
    }

    /** Starts Hibernate and gives us EntityManagers (used by the DAOs). */
    @Bean
    public LocalContainerEntityManagerFactoryBean entityManagerFactory(DataSource dataSource) {
        LocalContainerEntityManagerFactoryBean factory = new LocalContainerEntityManagerFactoryBean();
        factory.setDataSource(dataSource);
        factory.setPackagesToScan("com.payflow.entity");
        factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());

        Properties jpaProperties = new Properties();
        // MySQL: "validate" = check tables match the entities, never change them.
        // Tests:  "create-drop" = build the tables in H2 from the entities.
        jpaProperties.setProperty("hibernate.hbm2ddl.auto", env.getProperty("hibernate.hbm2ddl.auto", "validate"));
        jpaProperties.setProperty("hibernate.show_sql", env.getProperty("hibernate.show_sql", "false"));
        jpaProperties.setProperty("hibernate.format_sql", "true");
        // Run UPDATEs sorted by primary key. Two opposite transfers (A->B and B->A)
        // then lock the two account rows in the SAME order, so they cannot
        // deadlock waiting for each other.
        jpaProperties.setProperty("hibernate.order_updates", "true");
        factory.setJpaProperties(jpaProperties);
        return factory;
    }

    /**
     * Makes @Transactional work: begins a transaction before a service method,
     * commits if it returns normally, rolls back if it throws.
     */
    @Bean
    public PlatformTransactionManager transactionManager(EntityManagerFactory entityManagerFactory) {
        return new JpaTransactionManager(entityManagerFactory);
    }

    /**
     * Converts Hibernate/JPA exceptions thrown from @Repository classes into
     * Spring's DataAccessException family (e.g. DataIntegrityViolationException),
     * so services never depend on Hibernate-specific exception types.
     * Static because it is a BeanPostProcessor and must be created very early.
     */
    @Bean
    public static PersistenceExceptionTranslationPostProcessor exceptionTranslation() {
        return new PersistenceExceptionTranslationPostProcessor();
    }
}
