package io.mockx.service;

import io.mockx.entity.AgentRunEntity;
import io.mockx.entity.ConversationEntity;
import io.mockx.enums.AgentMode;
import io.mockx.enums.AgentRunStatus;
import io.mockx.common.error.Asserts;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.repository.AgentRunRepository;
import io.mockx.repository.ConversationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AgentRunService {
    private final ConversationRepository conversationRepository;
    private final AgentRunRepository agentRunRepository;

    public AgentRunService(ConversationRepository conversationRepository, AgentRunRepository agentRunRepository) {
        this.conversationRepository = conversationRepository;
        this.agentRunRepository = agentRunRepository;
    }

    @Transactional
    public AgentRunEntity create(ConversationEntity conversation, AgentMode mode, Long mockPlanId) {
        Asserts.notNull(conversationRepository.findByIdForUpdate(conversation.getId()).orElse(null),
                MockxErrorCodeEnum.AGENT_RUN_NOT_FOUND);
        Asserts.isTrue(!agentRunRepository.existsByConversationIdAndStatus(conversation.getId(), AgentRunStatus.RUNNING),
                MockxErrorCodeEnum.AGENT_RUN_ACTIVE);
        AgentRunEntity run = new AgentRunEntity();
        run.setConversationId(conversation.getId());
        run.setUserId(conversation.getUserId());
        run.setServerId(conversation.getServerId());
        run.setStatus(AgentRunStatus.RUNNING);
        run.setMode(mode);
        run.setMockPlanId(mockPlanId);
        run.setCompletedOperations(0);
        return agentRunRepository.save(run);
    }
}
