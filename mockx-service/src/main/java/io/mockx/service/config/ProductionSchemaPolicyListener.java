package io.mockx.service.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.env.ConfigurableEnvironment;

import java.util.Arrays;
import java.util.Locale;


public class ProductionSchemaPolicyListener implements ApplicationListener<ApplicationEnvironmentPreparedEvent> {

    private static final Logger log = LoggerFactory.getLogger(ProductionSchemaPolicyListener.class);

    @Override
    public void onApplicationEvent(ApplicationEnvironmentPreparedEvent event) {
        ConfigurableEnvironment environment = event.getEnvironment();
        if (!Arrays.asList(environment.getActiveProfiles()).contains("prod")) {
            return;
        }
        verifySchemaPolicy(environment.getProperty("spring.jpa.hibernate.ddl-auto"));
    }

    public void verifySchemaPolicy(String value) {
        String ddlAuto = value == null ? null : value.trim().toLowerCase(Locale.ROOT);
        if (!"validate".equals(ddlAuto)) {
            String message = "Production forbids Hibernate automatic schema mutation: spring.jpa.hibernate.ddl-auto="
                    + ddlAuto + " (only 'validate' is allowed). Apply schema changes via Flyway migration scripts.";
            log.error(message);
            throw new IllegalStateException(message);
        }
        log.info("Production schema policy check passed: ddl-auto=validate (schema source of truth is Flyway migrations)");
    }
}
