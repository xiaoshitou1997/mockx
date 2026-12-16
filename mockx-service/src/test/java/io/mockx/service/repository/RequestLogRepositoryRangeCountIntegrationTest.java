package io.mockx.service.repository;

import io.mockx.service.config.JpaAuditingConfig;

import io.mockx.service.entity.RequestLogEntity;
import io.mockx.service.entity.enums.ProtocolEnum;
import io.mockx.service.service.protocol.log.RequestLogStatusEnum;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.OffsetDateTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 环比窗口计数契约：半开区间 [from, to)——上界瞬时本身不计入（否则桶边界请求会在前后两窗双计）；
 * workspace 与 status 过滤独立生效。数据源为真实 PostgreSQL（Testcontainers）。
 */
@Testcontainers(disabledWithoutDocker = true)
@DataJpaTest(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(JpaAuditingConfig.class)
class RequestLogRepositoryRangeCountIntegrationTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    @DynamicPropertySource
    static void registerPostgresDataProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    private static final Instant RANGE_START = Instant.parse("2026-12-15T00:00:00Z");
    private static final Instant RANGE_END = Instant.parse("2026-12-15T02:00:00Z");

    @Autowired
    private RequestLogRepository requestLogRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    void rangeCountsUseHalfOpenIntervalAndScopeFilters() {
        saveLog(7L, RequestLogStatusEnum.MATCHED, RANGE_START.minusSeconds(3600));
        saveLog(7L, RequestLogStatusEnum.ERROR, RANGE_START);
        saveLog(7L, RequestLogStatusEnum.MATCHED, RANGE_START.plusSeconds(3600));
        saveLog(8L, RequestLogStatusEnum.MATCHED, RANGE_START.plusSeconds(3600));

        assertThat(requestLogRepository.countByCreatedAtRange(RANGE_START, RANGE_END)).isEqualTo(3);
        assertThat(requestLogRepository.countByCreatedAtRange(RANGE_START.minusSeconds(7200), RANGE_START)).isEqualTo(1);
        assertThat(requestLogRepository.countByCreatedAtRangeAndStatus(RANGE_START, RANGE_END, RequestLogStatusEnum.MATCHED)).isEqualTo(2);
        assertThat(requestLogRepository.countByCreatedAtRangeAndStatus(RANGE_START, RANGE_END, RequestLogStatusEnum.ERROR)).isEqualTo(1);
        assertThat(requestLogRepository.countByCreatedAtRangeAndStatus(RANGE_START.minusSeconds(7200), RANGE_START, RequestLogStatusEnum.MATCHED)).isEqualTo(1);
        assertThat(requestLogRepository.countByWorkspaceIdAndCreatedAtRange(7L, RANGE_START, RANGE_END)).isEqualTo(2);
        assertThat(requestLogRepository.countByWorkspaceIdAndCreatedAtRange(8L, RANGE_START, RANGE_END)).isEqualTo(1);
        assertThat(requestLogRepository.countByWorkspaceIdAndCreatedAtRangeAndStatus(7L, RANGE_START, RANGE_END, RequestLogStatusEnum.MATCHED)).isEqualTo(1);
        assertThat(requestLogRepository.countByWorkspaceIdAndCreatedAtRangeAndStatus(7L, RANGE_START, RANGE_END, RequestLogStatusEnum.ERROR)).isEqualTo(1);
    }

    private void saveLog(Long workspaceId, RequestLogStatusEnum status, Instant createdAt) {
        RequestLogEntity log = new RequestLogEntity();
        log.setTraceId("trace-" + workspaceId + "-" + status + "-" + createdAt);
        log.setServerId(10L);
        log.setWorkspaceId(workspaceId);
        log.setProtocol(ProtocolEnum.HTTP);
        log.setStatus(status);
        log.setDurationMs(12L);
        log.setRequestPayload(Map.of("method", "GET"));
        log.setResponsePayload(Map.of("code", 200));
        requestLogRepository.saveAndFlush(log);
        // created_at 由审计落当前时刻，窗口归属测试需要精确时刻，落库后定点回写并清空一级缓存防止脏检查回写
        entityManager.createNativeQuery("update request_logs set created_at = :createdAt where id = :id")
                .setParameter("createdAt", OffsetDateTime.ofInstant(createdAt, ZoneOffset.UTC))
                .setParameter("id", log.getId())
                .executeUpdate();
        entityManager.clear();
    }
}
