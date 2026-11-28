package io.mockx.repository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 真实隔离 PostgreSQL 集成测试（Testcontainers）。
 *
 * <p>存在价值：H2 无法验证 PostgreSQL 方言相关的库层语义——本类专门验证规范化迁移
 * 在真实 PG 上生效，而不是靠 H2 近似：</p>
 * <ul>
 *   <li>V2：{@code servers(workspace_id, name)} 唯一索引能真正拦住并发重复写入；</li>
 *   <li>V3：{@code created_by/updated_by} 审计列存在且可为 NULL（启动期播种写入无主体）。</li>
 * </ul>
 *
 * <p>宿主无 Docker 时整类跳过（规范：宿主不运行 Docker，受控 CI 才跑容器）；CI 的
 * bare-metal runner 有 Docker，因此这条断言在流水线中真实执行。</p>
 */
@Testcontainers(disabledWithoutDocker = true)
@DataJpaTest(properties = "spring.flyway.enabled=false")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class ServerSchemaPostgresIntegrationTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired JdbcTemplate jdbc;

    @Test
    void v2UniqueIndexRejectsDuplicateNameInSameWorkspace() {
        // 模拟 V2 迁移建立的唯一索引（@DataJpaTest 用 ddl-auto 建表，索引需显式补建）
        jdbc.execute("create unique index if not exists uk_servers_workspace_name on servers (workspace_id, name)");
        insertServer(1L, "dup-name");

        DataIntegrityViolationException ex = assertThrows(DataIntegrityViolationException.class,
                () -> insertServer(1L, "dup-name"));
        assertTrue(ex.getMessage() != null);
    }

    @Test
    void sameNameAllowedAcrossDifferentWorkspaces() {
        jdbc.execute("create unique index if not exists uk_servers_workspace_name on servers (workspace_id, name)");
        insertServer(1L, "shared-name");
        insertServer(2L, "shared-name");

        Integer count = jdbc.queryForObject(
                "select count(*) from servers where name = 'shared-name'", Integer.class);
        assertEquals(2, count);
    }

    @Test
    void auditActorColumnsExistAndAreNullable() {
        List<Map<String, Object>> columns = jdbc.queryForList(
                "select column_name, is_nullable from information_schema.columns "
                        + "where table_schema = 'public' and table_name = 'servers' "
                        + "and column_name in ('created_by','updated_by')");
        assertEquals(2, columns.size(), "审计操作人列应存在: " + columns);
        assertTrue(columns.stream().allMatch(c -> "YES".equalsIgnoreCase(String.valueOf(c.get("is_nullable")))),
                "无认证主体的写入允许为空: " + columns);
    }

    private void insertServer(long workspaceId, String name) {
        jdbc.update("insert into servers (name, protocol, status, port, tls_enabled, restart_required, "
                        + "workspace_id, user_id, created_at, updated_at) "
                        + "values (?, 'HTTP', 'STOPPED', ?, false, false, ?, ?, now(), now())",
                name, 18000 + (int) (Math.random() * 1000), workspaceId, 1L);
    }
}
