package io.mockx.service.repository;

import io.mockx.service.config.JpaAuditingConfig;

import io.mockx.service.entity.ServerEntity;
import io.mockx.service.entity.enums.ProtocolEnum;
import io.mockx.service.entity.enums.ServerEnvironmentEnum;
import io.mockx.service.entity.enums.ServerStatusEnum;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import io.mockx.service.repository.ServerRepository;

@Testcontainers(disabledWithoutDocker = true)
@DataJpaTest(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(JpaAuditingConfig.class)
class ServerRepositoryTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    @DynamicPropertySource
    static void registerPostgresDataProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private ServerRepository serverRepository;

    @Test
    void findPageFiltersTypedMetadata() {
        save("Orders", "payment edge", ServerEnvironmentEnum.STAGING, Arrays.asList("payments", "critical"), 8081);
        save("Catalog", "product edge", ServerEnvironmentEnum.PRODUCTION, Arrays.asList("catalog"), 8082);

        var result = serverRepository.findPage("HTTP", "STOPPED",
                "STAGING", "payments", 5L, "payment", PageRequest.of(0, 10));

        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.getContent().get(0).getName()).isEqualTo("Orders");
    }

    private void save(String name, String description, ServerEnvironmentEnum environment,
                      List<String> tags, int port) {
        ServerEntity server = new ServerEntity();
        server.setName(name);
        server.setDescription(description);
        server.setEnvironment(environment);
        server.setTags(tags);
        server.setProtocol(ProtocolEnum.HTTP);
        server.setHost("0.0.0.0");
        server.setPort(port);
        server.setTlsEnabled(false);
        server.setStatus(ServerStatusEnum.STOPPED);
        server.setWorkspaceId(2L);
        server.setWorkspaceId(5L);
        serverRepository.save(server);
    }
}
