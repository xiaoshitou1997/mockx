package io.mockx.config;

import org.hibernate.dialect.MySQL8Dialect;

public class Utf8mb4MySQL8Dialect extends MySQL8Dialect {
    @Override
    public String getTableTypeString() {
        return super.getTableTypeString() + " default charset=utf8mb4 collate=utf8mb4_unicode_ci";
    }
}
