package io.mockx.service.repository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

@Testcontainers(disabledWithoutDocker = true)
@DataJpaTest(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class ServerSchemaPostgresIntegrationTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    // 容器数据源接线（此前缺失：无 Docker 时被 skip 掩盖，有 Docker 时落到 application.yml 无密码配置报 SCRAM）
    @DynamicPropertySource
    static void registerPostgresDataProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired JdbcTemplate jdbc;

    @Test
    void v2UniqueIndexRejectsDuplicateNameInSameWorkspace() {
        jdbc.execute("create unique index if not exists uk_servers_workspace_name on servers (workspace_id, name)");
        insertServer(1L, "dup-name");

        DataIntegrityViolationException ex = catchThrowableOfType(() -> insertServer(1L, "dup-name"), DataIntegrityViolationException.class);
        assertThat(ex).isNotNull();
        assertThat(ex.getMessage() != null).isTrue();
    }

    @Test
    void sameNameAllowedAcrossDifferentWorkspaces() {
        jdbc.execute("create unique index if not exists uk_servers_workspace_name on servers (workspace_id, name)");
        insertServer(1L, "shared-name");
        insertServer(2L, "shared-name");

        Integer count = jdbc.queryForObject(
                "select count(*) from servers where name = 'shared-name'", Integer.class);
        assertThat(count).isEqualTo(2);
    }

    @Test
    void auditActorColumnsExistAndAreNullable() {
        List<Map<String, Object>> columns = jdbc.queryForList(
                "select column_name, is_nullable from information_schema.columns "
                        + "where table_schema = 'public' and table_name = 'servers' "
                        + "and column_name in ('created_by','updated_by')");
        assertThat(columns.size()).as("audit actor columns should exist: " + columns).isEqualTo(2);
        assertThat(columns.stream().allMatch(c -> "YES".equalsIgnoreCase(String.valueOf(c.get("is_nullable"))))).as("writes without an authenticated actor are allowed to be null: " + columns).isTrue();
    }

    private void insertServer(long workspaceId, String name) {
        jdbc.update("insert into servers (name, protocol, status, port, tls_enabled, restart_required, "
                        + "workspace_id, user_id, created_at, updated_at) "
                        + "values (?, 'HTTP', 'STOPPED', ?, false, false, ?, ?, now(), now())",
                name, 18000 + (int) (Math.random() * 1000), workspaceId, 1L);
    }
}
