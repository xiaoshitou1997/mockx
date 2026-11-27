package io.mockx.repository;

import io.mockx.entity.ServerEntity;
import io.mockx.enums.Protocol;
import io.mockx.enums.ServerEnvironment;
import io.mockx.enums.ServerStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DataJpaTest(properties = {
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.jpa.properties.hibernate.globally_quoted_identifiers=true"
})
class ServerRepositoryTest {

    @Autowired
    private ServerRepository serverRepository;

    @Test
    void findPageFiltersTypedMetadata() {
        save("Orders", "payment edge", ServerEnvironment.STAGING, Arrays.asList("payments", "critical"), 8081);
        save("Catalog", "product edge", ServerEnvironment.PRODUCTION, Arrays.asList("catalog"), 8082);

        Page<ServerEntity> result = serverRepository.findPage(Protocol.HTTP, ServerStatus.STOPPED,
                ServerEnvironment.STAGING, "payments", 5L, "payment", PageRequest.of(0, 10));

        assertEquals(1, result.getTotalElements());
        assertEquals("Orders", result.getContent().get(0).getName());
    }

    private void save(String name, String description, ServerEnvironment environment,
                      List<String> tags, int port) {
        ServerEntity server = new ServerEntity();
        server.setName(name);
        server.setDescription(description);
        server.setEnvironment(environment);
        server.setTags(tags);
        server.setProtocol(Protocol.HTTP);
        server.setHost("0.0.0.0");
        server.setPort(port);
        server.setTlsEnabled(false);
        server.setStatus(ServerStatus.STOPPED);
        server.setUserId(2L);
        server.setWorkspaceId(5L);
        serverRepository.save(server);
    }
}
