package io.mockx.repository;

import io.mockx.config.JpaAuditingConfig;

import io.mockx.entity.ConversationEntity;
import io.mockx.entity.ServerEntity;
import io.mockx.enums.ConversationStatusEnum;
import io.mockx.enums.ProtocolEnum;
import io.mockx.enums.ServerStatusEnum;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties = "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect")
@Import(JpaAuditingConfig.class)
class ConversationRepositoryTest {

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
        server.setUserId(USER_ID);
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
