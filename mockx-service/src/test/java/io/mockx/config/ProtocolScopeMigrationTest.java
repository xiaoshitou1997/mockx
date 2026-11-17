package io.mockx.config;

import io.mockx.service.ServerManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

/**
 * V2.8 协议范围迁移（ProtocolScopeMigration）行为验证：
 * 用最小 schema 验证级联删除的 SQL 逻辑与幂等性。
 */
class ProtocolScopeMigrationTest {

    private JdbcTemplate jdbc;
    private ServerManager serverManager;

    @BeforeEach
    void setUp() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:mockx_migration;DB_CLOSE_DELAY=-1");
        jdbc = new JdbcTemplate(dataSource);
        serverManager = mock(ServerManager.class);
        // 具名 H2 内存库（DB_CLOSE_DELAY=-1）在同 JVM 内跨测试方法存活，先清库再建最小 schema
        jdbc.execute("DROP ALL OBJECTS");
        createTables();
    }

    private void createTables() {
        jdbc.execute("CREATE TABLE servers (id BIGINT PRIMARY KEY, protocol VARCHAR(16))");
        jdbc.execute("CREATE TABLE endpoints (id BIGINT PRIMARY KEY, server_id BIGINT)");
        jdbc.execute("CREATE TABLE scenes (id BIGINT PRIMARY KEY, endpoint_id BIGINT)");
        jdbc.execute("CREATE TABLE request_logs (id BIGINT PRIMARY KEY, server_id BIGINT)");
        jdbc.execute("CREATE TABLE attachments (id BIGINT PRIMARY KEY, server_id BIGINT)");
        jdbc.execute("CREATE TABLE conversations (id BIGINT PRIMARY KEY, server_id BIGINT)");
        jdbc.execute("CREATE TABLE conversation_messages (id BIGINT PRIMARY KEY, server_id BIGINT)");
        jdbc.execute("CREATE TABLE agent_runs (id BIGINT PRIMARY KEY, server_id BIGINT)");
        jdbc.execute("CREATE TABLE agent_run_operations (id BIGINT PRIMARY KEY, agent_run_id BIGINT)");
        jdbc.execute("CREATE TABLE mock_plans (id BIGINT PRIMARY KEY, server_id BIGINT)");
        jdbc.execute("CREATE TABLE templates (id BIGINT PRIMARY KEY, protocol VARCHAR(16))");
        jdbc.execute("CREATE TABLE template_endpoints (id BIGINT PRIMARY KEY, template_id BIGINT)");
        jdbc.execute("CREATE TABLE template_scenes (id BIGINT PRIMARY KEY, template_endpoint_id BIGINT)");
    }

    private void seed() {
        // MQTT 域
        jdbc.update("INSERT INTO servers VALUES (1, 'MQTT')");
        jdbc.update("INSERT INTO servers VALUES (2, 'MQTT')");
        jdbc.update("INSERT INTO endpoints VALUES (11, 1)");
        jdbc.update("INSERT INTO scenes VALUES (21, 11)");
        jdbc.update("INSERT INTO request_logs VALUES (31, 1)");
        jdbc.update("INSERT INTO attachments VALUES (41, 1)");
        jdbc.update("INSERT INTO conversations VALUES (51, 2)");
        jdbc.update("INSERT INTO conversation_messages VALUES (61, 2)");
        jdbc.update("INSERT INTO agent_runs VALUES (71, 2)");
        jdbc.update("INSERT INTO agent_run_operations VALUES (81, 71)");
        jdbc.update("INSERT INTO mock_plans VALUES (91, 2)");
        jdbc.update("INSERT INTO templates VALUES (101, 'MQTT')");
        jdbc.update("INSERT INTO template_endpoints VALUES (111, 101)");
        jdbc.update("INSERT INTO template_scenes VALUES (121, 111)");
        // 保留域
        jdbc.update("INSERT INTO servers VALUES (3, 'HTTP')");
        jdbc.update("INSERT INTO endpoints VALUES (12, 3)");
        jdbc.update("INSERT INTO scenes VALUES (22, 12)");
        jdbc.update("INSERT INTO request_logs VALUES (32, 3)");
        jdbc.update("INSERT INTO conversations VALUES (52, 3)");
        jdbc.update("INSERT INTO conversation_messages VALUES (62, 3)");
        jdbc.update("INSERT INTO agent_runs VALUES (72, 3)");
        jdbc.update("INSERT INTO agent_run_operations VALUES (82, 72)");
        jdbc.update("INSERT INTO mock_plans VALUES (92, 3)");
        jdbc.update("INSERT INTO templates VALUES (102, 'HTTP')");
        jdbc.update("INSERT INTO template_endpoints VALUES (112, 102)");
        jdbc.update("INSERT INTO template_scenes VALUES (122, 112)");
    }

    private long count(String table) {
        Long n = jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Long.class);
        return n == null ? 0 : n;
    }

    @Test
    void deletesMqttResourcesAndKeepsRetainedProtocols() {
        seed();

        new ProtocolScopeMigration(jdbc, serverManager).run(null);

        assertEquals(1, count("servers"));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM servers WHERE protocol = 'MQTT'", Long.class));
        assertEquals(1, count("endpoints"));
        assertEquals(1, count("scenes"));
        assertEquals(1, count("request_logs"));
        assertEquals(0, count("attachments"));
        assertEquals(1, count("conversations"));
        assertEquals(1, count("conversation_messages"));
        assertEquals(1, count("agent_runs"));
        assertEquals(1, count("agent_run_operations"));
        assertEquals(1, count("mock_plans"));
        assertEquals(1, count("templates"));
        assertEquals(1, count("template_endpoints"));
        assertEquals(1, count("template_scenes"));
        verify(serverManager).destroyCache(1L);
        verify(serverManager).destroyCache(2L);
    }

    @Test
    void reRunIsIdempotent() {
        seed();

        ProtocolScopeMigration migration = new ProtocolScopeMigration(jdbc, serverManager);
        migration.run(null);
        migration.run(null);

        assertEquals(1, count("servers"));
        assertEquals(1, count("endpoints"));
        assertEquals(1, count("templates"));
    }

    @Test
    void cacheEvictionFailureDoesNotAbortMigration() {
        seed();
        // 回归（2026-10-19 真实 PG 验证发现）：Redis 不可用时 destroyCache 抛异常，
        // 曾导致模板删除被跳过且应用启动直接失败。缓存清理必须是尽力而为。
        doThrow(new RuntimeException("redis down")).when(serverManager).destroyCache(anyLong());

        assertDoesNotThrow(() -> new ProtocolScopeMigration(jdbc, serverManager).run(null));

        assertEquals(1, count("servers"));
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM templates WHERE protocol = 'MQTT'", Long.class));
        assertEquals(1, count("templates"));
        assertEquals(1, count("template_endpoints"));
        assertEquals(1, count("template_scenes"));
    }

    @Test
    void noMqttRowsIsNoOp() {
        jdbc.update("INSERT INTO servers VALUES (3, 'HTTP')");
        jdbc.update("INSERT INTO templates VALUES (102, 'HTTP')");

        new ProtocolScopeMigration(jdbc, serverManager).run(null);

        assertEquals(1, count("servers"));
        assertEquals(1, count("templates"));
    }
}
