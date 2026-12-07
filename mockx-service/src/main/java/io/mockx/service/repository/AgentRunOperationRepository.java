package io.mockx.service.repository;

import io.mockx.service.entity.AgentRunOperationEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Collection;


public interface AgentRunOperationRepository extends JpaRepository<AgentRunOperationEntity, Long> {

    int MAX_AGENT_OPERATION_ROWS = 200;

    List<AgentRunOperationEntity> findByAgentRunIdOrderBySequenceAsc(Long agentRunId);

    List<AgentRunOperationEntity> findTop200ByAgentRunIdOrderBySequenceAsc(Long agentRunId);

    List<AgentRunOperationEntity> findByAgentRunIdInOrderBySequenceAsc(Collection<Long> agentRunIds);

    void deleteByAgentRunIdIn(Collection<Long> agentRunIds);
}
