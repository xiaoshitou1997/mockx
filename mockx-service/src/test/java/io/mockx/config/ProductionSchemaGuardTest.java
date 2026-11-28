package io.mockx.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 生产 schema 护栏单测：确认只有 validate 被放行，
 * update/create/create-drop 一律拒绝启动（规范：生产禁止 Hibernate 自动改 schema）。
 */
class ProductionSchemaGuardTest {

    @Test
    void validateIsAccepted() {
        assertDoesNotThrow(() -> new ProductionSchemaGuard("validate").verifySchemaPolicy());
        // 大小写与空白容错
        assertDoesNotThrow(() -> new ProductionSchemaGuard("  VALIDATE ").verifySchemaPolicy());
    }

    @Test
    void nullFallsBackToValidate() {
        assertDoesNotThrow(() -> new ProductionSchemaGuard(null).verifySchemaPolicy());
    }

    @Test
    void updateIsRejected() {
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> new ProductionSchemaGuard("update").verifySchemaPolicy());
        assertEquals(true, ex.getMessage().contains("ddl-auto=update"));
    }

    @Test
    void createDropIsRejected() {
        assertThrows(IllegalStateException.class,
                () -> new ProductionSchemaGuard("create-drop").verifySchemaPolicy());
    }

    @Test
    void createIsRejected() {
        assertThrows(IllegalStateException.class,
                () -> new ProductionSchemaGuard("create").verifySchemaPolicy());
    }
}
