package io.mockx.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;

import java.util.Locale;

/**
 * Production guard: refuses startup when Hibernate is allowed to mutate the schema.
 *
 * <p>The schema source of truth is versioned migration scripts (java-guide
 * "Database and transactions": production must not auto-rebuild; {@code create-drop}
 * /{@code update} are dev/test only). {@code application-prod.yml} defaults to
 * {@code validate}, but environment variables ({@code MOCKX_DDL_AUTO} /
 * {@code SPRING_JPA_HIBERNATE_DDL_AUTO}) can override it, silently mutating the
 * production database. This guard checks right after startup and kills the process
 * before any business traffic.</p>
 *
 * <p>{@code ApplicationReadyEvent} is used instead of constructor-time validation:
 * configuration binding is complete, failure messages are readable, and no request
 * has been served yet. Throwing makes Spring Boot exit non-zero with a clear reason.</p>
 */
@Configuration
@Profile("prod")
public class ProductionSchemaGuard {

    private static final Logger log = LoggerFactory.getLogger(ProductionSchemaGuard.class);

    private final String ddlAuto;

    public ProductionSchemaGuard(Environment environment) {
        String value = environment.getProperty("spring.jpa.hibernate.ddl-auto", "validate");
        this.ddlAuto = value == null ? "validate" : value.trim().toLowerCase(Locale.ROOT);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void verifySchemaPolicy() {
        if (!"validate".equals(ddlAuto)) {
            String message = "Production forbids Hibernate automatic schema mutation: spring.jpa.hibernate.ddl-auto="
                    + ddlAuto + " (only 'validate' is allowed). Apply schema changes via Flyway migration scripts.";
            log.error(message);
            throw new IllegalStateException(message);
        }
        log.info("Production schema policy check passed: ddl-auto=validate (schema source of truth is Flyway migrations)");
    }
}
