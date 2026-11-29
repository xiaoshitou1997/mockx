package io.mockx.repository;

import io.mockx.entity.AgentRunEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.List;

import io.mockx.enums.AgentRunStatus;
public interface AgentRunRepository extends JpaRepository<AgentRunEntity, Long> {
    Optional<AgentRunEntity> findFirstByConversationIdOrderByIdDesc(Long conversationId);

    Optional<AgentRunEntity> findFirstByMockPlanIdOrderByIdDesc(Long mockPlanId);

    Optional<AgentRunEntity> findByIdAndConversationId(Long id, Long conversationId);

    boolean existsByConversationIdAndStatus(Long conversationId, AgentRunStatus status);

    List<AgentRunEntity> findByConversationId(Long conversationId);

    void deleteByConversationId(Long conversationId);
}
