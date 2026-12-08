package io.mockx.service.repository;

import io.mockx.service.entity.ConversationMessageEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;


public interface ConversationMessageRepository extends JpaRepository<ConversationMessageEntity, Long> {

    int MAX_MESSAGE_ROWS = 200;

    List<ConversationMessageEntity> findByConversationIdOrderByIdAsc(Long conversationId);

    org.springframework.data.domain.Page<ConversationMessageEntity> findByConversationIdOrderByIdDesc(Long conversationId, org.springframework.data.domain.Pageable pageable);

    void deleteByConversationId(Long conversationId);
}
