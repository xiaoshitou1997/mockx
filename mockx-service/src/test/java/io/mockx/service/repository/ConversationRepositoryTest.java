package io.mockx.service.repository;

import io.mockx.service.config.JpaAuditingConfig;

import io.mockx.service.entity.ConversationEntity;
import io.mockx.service.entity.ServerEntity;
import io.mockx.service.entity.enums.ConversationStatusEnum;
import io.mockx.service.entity.enums.ProtocolEnum;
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

import static org.assertj.core.api.Assertions.assertThat;
import io.mockx.service.repository.ConversationRepository;
import io.mockx.service.repository.ServerRepository;

@Testcontainers(disabledWithoutDocker = true)
@DataJpaTest(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(JpaAuditingConfig.class)
class ConversationRepositoryTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    @DynamicPropertySource
    static void registerPostgresDataProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    private static final long USER_ID = 2L;

    @Autowired
    private ConversationRepository conversationRepository;
    @Autowired
    private ServerRepository serverRepository;

    @Test
    void searchExcludesConversationsWhoseServerWasDeleted() {
        Long liveServerId = saveServer("Live");
        saveConversation("Live conversation", liveServerId);
        saveConversation("Orphan conversation", 999_999L);

        var result = conversationRepository.searchByUserId(
                USER_ID, "", null, PageRequest.of(0, 10));

        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.getContent().size()).isEqualTo(1);
        assertThat(result.getContent().get(0).getTitle()).isEqualTo("Live conversation");
    }

    private Long saveServer(String name) {
        ServerEntity server = new ServerEntity();
        server.setName(name);
        server.setProtocol(ProtocolEnum.HTTP);
        server.setHost("0.0.0.0");
        server.setPort(18081);
        server.setTlsEnabled(false);
        server.setStatus(ServerStatusEnum.STOPPED);
        server.setWorkspaceId(USER_ID);
        server.setWorkspaceId(5L);
        return serverRepository.save(server).getId();
    }

    private void saveConversation(String title, Long serverId) {
        ConversationEntity conversation = new ConversationEntity();
        conversation.setUserId(USER_ID);
        conversation.setServerId(serverId);
        conversation.setTitle(title);
        conversation.setStatus(ConversationStatusEnum.ACTIVE);
        conversationRepository.save(conversation);
    }
}
