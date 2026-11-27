package io.mockx.repository;

import io.mockx.entity.ConversationEntity;
import io.mockx.entity.ServerEntity;
import io.mockx.enums.ConversationStatus;
import io.mockx.enums.Protocol;
import io.mockx.enums.ServerStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DataJpaTest(properties = {
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.jpa.properties.hibernate.globally_quoted_identifiers=true"
})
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
        // Server 已删除（级联清理上线前遗留的孤儿会话）
        saveConversation("Orphan conversation", 999_999L);

        Page<ConversationEntity> result = conversationRepository.searchByUserId(
                USER_ID, "", null, PageRequest.of(0, 10));

        assertEquals(1, result.getTotalElements());
        assertEquals(1, result.getContent().size());
        assertEquals("Live conversation", result.getContent().get(0).getTitle());
    }

    private Long saveServer(String name) {
        ServerEntity server = new ServerEntity();
        server.setName(name);
        server.setProtocol(Protocol.HTTP);
        server.setHost("0.0.0.0");
        server.setPort(18081);
        server.setTlsEnabled(false);
        server.setStatus(ServerStatus.STOPPED);
        server.setUserId(USER_ID);
        server.setWorkspaceId(5L);
        return serverRepository.save(server).getId();
    }

    private void saveConversation(String title, Long serverId) {
        ConversationEntity conversation = new ConversationEntity();
        conversation.setUserId(USER_ID);
        conversation.setServerId(serverId);
        conversation.setTitle(title);
        conversation.setStatus(ConversationStatus.ACTIVE);
        conversationRepository.save(conversation);
    }
}
