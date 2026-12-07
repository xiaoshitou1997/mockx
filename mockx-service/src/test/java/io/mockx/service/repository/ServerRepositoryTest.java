package io.mockx.service.repository;

import io.mockx.service.config.JpaAuditingConfig;

import io.mockx.service.entity.ServerEntity;
import io.mockx.service.enums.ProtocolEnum;
import io.mockx.service.enums.ServerEnvironmentEnum;
import io.mockx.service.enums.ServerStatusEnum;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import io.mockx.service.repository.ServerRepository;

@DataJpaTest(properties = {
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.jpa.properties.hibernate.globally_quoted_identifiers=true"
})
@Import(JpaAuditingConfig.class)
class ServerRepositoryTest {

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
        server.setUserId(2L);
        server.setWorkspaceId(5L);
        serverRepository.save(server);
    }
}
