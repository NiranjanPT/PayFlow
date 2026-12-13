package com.payflow;

import com.payflow.config.RootConfig;
import com.payflow.config.WebConfig;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;

import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Runs Spring tests on H2 even when the environment contains deployment credentials. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Inherited
@SpringJUnitWebConfig(classes = { RootConfig.class, WebConfig.class })
@TestPropertySource("classpath:payflow-test.properties")
public @interface PayFlowIntegrationTest {
}
