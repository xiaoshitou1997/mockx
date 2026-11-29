package io.mockx.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Production schema guard unit tests: only 'validate' passes;
 * update/create/create-drop must abort startup (production forbids Hibernate schema mutation).
 */
class ProductionSchemaGuardTest {

    private static ProductionSchemaGuard guard(String ddlAuto) {
        MockEnvironment env = new MockEnvironment();
        if (ddlAuto != null) {
            env.setProperty("spring.jpa.hibernate.ddl-auto", ddlAuto);
        }
        return new ProductionSchemaGuard(env);
    }

    @Test
    void validateIsAccepted() {
        assertDoesNotThrow(() -> guard("validate").verifySchemaPolicy());
        // Case and whitespace tolerant
        assertDoesNotThrow(() -> guard("  VALIDATE ").verifySchemaPolicy());
    }

    @Test
    void missingPropertyFallsBackToValidate() {
        assertDoesNotThrow(() -> guard(null).verifySchemaPolicy());
    }

    @Test
    void updateIsRejected() {
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> guard("update").verifySchemaPolicy());
        assertEquals(true, ex.getMessage().contains("ddl-auto=update"));
    }

    @Test
    void createDropIsRejected() {
        assertThrows(IllegalStateException.class,
                () -> guard("create-drop").verifySchemaPolicy());
    }

    @Test
    void createIsRejected() {
        assertThrows(IllegalStateException.class,
                () -> guard("create").verifySchemaPolicy());
    }
}
