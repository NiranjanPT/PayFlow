package com.payflow.config;

import com.payflow.security.CredentialAttemptLimiter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * The ROOT application context: everything that is not web-specific.
 * Services and DAOs live here so they could be reused without the web layer.
 */
@Configuration
@ComponentScan(basePackages = { "com.payflow.service", "com.payflow.dao" })
@Import(PersistenceConfig.class)
public class RootConfig {

    /**
     * BCrypt hashes passwords and PINs. It is deliberately slow and adds a
     * random salt, so stolen hashes are expensive to crack.
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public CredentialAttemptLimiter credentialAttemptLimiter() {
        return new CredentialAttemptLimiter();
    }
}
