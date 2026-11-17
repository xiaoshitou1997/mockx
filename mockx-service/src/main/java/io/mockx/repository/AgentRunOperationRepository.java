package io.mockx.repository;

import io.mockx.entity.AgentRunOperationEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Collection;

public interface AgentRunOperationRepository extends JpaRepository<AgentRunOperationEntity, Long> {
    List<AgentRunOperationEntity> findByAgentRunIdOrderBySequenceAsc(Long agentRunId);

    void deleteByAgentRunIdIn(Collection<Long> agentRunIds);
}
