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
 * Values come from db.properties on the classpath. In the real app that is
 * src/main/resources/db.properties (MySQL, git-ignored). During tests,
 * src/test/resources/db.properties (H2) comes first on the classpath, so the
 * same code talks to H2 instead.
 */
@Configuration
@EnableTransactionManagement
@PropertySource("classpath:db.properties")
public class PersistenceConfig {

    private final Environment env;

    public PersistenceConfig(Environment env) {
        this.env = env;
    }

    /** A pool of ready-made database connections, reused across requests. */
    @Bean
    public DataSource dataSource() {
        HikariConfig config = new HikariConfig();
        config.setPoolName("PayFlowPool");
        config.setDriverClassName(env.getRequiredProperty("db.driver"));
        config.setJdbcUrl(env.getRequiredProperty("db.url"));
        config.setUsername(env.getRequiredProperty("db.username"));
        config.setPassword(env.getProperty("db.password", ""));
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
        jpaProperties.setProperty("hibernate.hbm2ddl.auto", env.getRequiredProperty("hibernate.hbm2ddl.auto"));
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
