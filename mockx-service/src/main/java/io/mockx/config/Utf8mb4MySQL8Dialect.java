package io.mockx.config;

import org.hibernate.dialect.MySQLDialect;

/**
 * Hibernate 7（Boot 4）：MySQL8Dialect 已移除，统一基类 MySQLDialect（按 server 版本自适应）。
 * 保留建表默认 utf8mb4（与 MySQL8 服务端 utf8mb4_unicode_ci 对齐）。
 */
public class Utf8mb4MySQL8Dialect extends MySQLDialect {
    @Override
    public String getTableTypeString() {
        return super.getTableTypeString() + " default charset=utf8mb4 collate=utf8mb4_unicode_ci";
    }
}
