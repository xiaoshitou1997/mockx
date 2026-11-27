package io.mockx.service;

import io.mockx.entity.AgentRunEntity;
import io.mockx.entity.ConversationEntity;
import io.mockx.enums.AgentMode;
import io.mockx.enums.AgentRunStatus;
import io.mockx.common.error.ServiceException;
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
        conversationRepository.findByIdForUpdate(conversation.getId())
                .orElseThrow(() -> new ServiceException(MockxErrorCodeEnum.AGENT_RUN_NOT_FOUND));
        if (agentRunRepository.existsByConversationIdAndStatus(conversation.getId(), AgentRunStatus.RUNNING)) {
            // PLAN/BUILD 一律互斥：同会话并发多个 Agent 会交错写消息与操作记录（2026-09-15 走查裁决）
            throw new ServiceException(MockxErrorCodeEnum.AGENT_RUN_ACTIVE);
        }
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
