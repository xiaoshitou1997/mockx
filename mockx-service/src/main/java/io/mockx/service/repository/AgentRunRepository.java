package io.mockx.service.repository;

import io.mockx.service.entity.AgentRunEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.List;

import io.mockx.service.entity.enums.AgentRunStatusEnum;


public interface AgentRunRepository extends JpaRepository<AgentRunEntity, Long> {

    int MAX_AGENT_RUN_ROWS = 200;

    Optional<AgentRunEntity> findFirstByConversationIdOrderByIdDesc(Long conversationId);

    Optional<AgentRunEntity> findFirstByMockPlanIdOrderByIdDesc(Long mockPlanId);

    Optional<AgentRunEntity> findByIdAndConversationId(Long id, Long conversationId);

    boolean existsByConversationIdAndStatus(Long conversationId, AgentRunStatusEnum status);

    List<AgentRunEntity> findByConversationId(Long conversationId);

    List<AgentRunEntity> findTop200ByConversationIdOrderByIdDesc(Long conversationId);

    void deleteByConversationId(Long conversationId);
}
