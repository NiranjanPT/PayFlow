package com.payflow.config;

import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/**
 * The ROOT application context: everything that is not web-specific.
 * Services and DAOs live here so they could be reused without the web layer.
 */
@Configuration
@ComponentScan(basePackages = { "com.payflow.service", "com.payflow.dao" })
@Import(PersistenceConfig.class)
public class RootConfig {
}
