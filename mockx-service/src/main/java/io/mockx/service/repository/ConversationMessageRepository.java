package io.mockx.service.repository;

import io.mockx.service.entity.ConversationMessageEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;


public interface ConversationMessageRepository extends JpaRepository<ConversationMessageEntity, Long> {

    int MAX_MESSAGE_ROWS = 200;

    List<ConversationMessageEntity> findByConversationIdOrderByIdAsc(Long conversationId);

    List<ConversationMessageEntity> findTop200ByConversationIdOrderByIdAsc(Long conversationId);

    List<ConversationMessageEntity> findTop200ByConversationIdOrderByIdDesc(Long conversationId);

    void deleteByConversationId(Long conversationId);
}
