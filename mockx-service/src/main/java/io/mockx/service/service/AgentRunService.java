package io.mockx.service.service;

import io.mockx.service.entity.AgentRunEntity;
import io.mockx.service.entity.ConversationEntity;
import io.mockx.service.entity.enums.AgentModeEnum;
import io.mockx.service.entity.enums.AgentRunStatusEnum;
import io.mockx.common.error.Asserts;
import io.mockx.service.repository.AgentRunRepository;
import io.mockx.service.repository.ConversationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import io.mockx.service.exception.AgentErrorCodeEnum;


@Service
public class AgentRunService {
    private final ConversationRepository conversationRepository;
    private final AgentRunRepository agentRunRepository;

    public AgentRunService(ConversationRepository conversationRepository, AgentRunRepository agentRunRepository) {
        this.conversationRepository = conversationRepository;
        this.agentRunRepository = agentRunRepository;
    }

    @Transactional
    public AgentRunEntity create(ConversationEntity conversation, AgentModeEnum mode, Long mockPlanId) {
        Asserts.notNull(conversationRepository.findByIdForUpdate(conversation.getId()).orElse(null),
                AgentErrorCodeEnum.AGENT_RUN_NOT_FOUND);
        Asserts.isTrue(!agentRunRepository.existsByConversationIdAndStatus(conversation.getId(), AgentRunStatusEnum.RUNNING),
                AgentErrorCodeEnum.AGENT_RUN_ACTIVE);
        AgentRunEntity run = new AgentRunEntity();
        run.setConversationId(conversation.getId());
        run.setUserId(conversation.getUserId());
        run.setServerId(conversation.getServerId());
        run.setStatus(AgentRunStatusEnum.RUNNING);
        run.setMode(mode);
        run.setMockPlanId(mockPlanId);
        run.setCompletedOperations(0);
        return agentRunRepository.save(run);
    }
}
