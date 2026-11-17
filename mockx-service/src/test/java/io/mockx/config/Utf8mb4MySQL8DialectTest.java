package io.mockx.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class Utf8mb4MySQL8DialectTest {
    @Test
    void createsTablesWithUtf8mb4() {
        String tableType = new Utf8mb4MySQL8Dialect().getTableTypeString();

        assertTrue(tableType.contains("default charset=utf8mb4"));
        assertTrue(tableType.contains("collate=utf8mb4_unicode_ci"));
    }
}
