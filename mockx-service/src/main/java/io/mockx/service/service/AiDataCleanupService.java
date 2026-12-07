package io.mockx.service.service;

import io.mockx.service.entity.AgentRunEntity;
import io.mockx.service.entity.ConversationEntity;
import io.mockx.service.repository.AgentRunOperationRepository;
import io.mockx.service.repository.AgentRunRepository;
import io.mockx.service.repository.ConversationMessageRepository;
import io.mockx.service.repository.ConversationRepository;
import io.mockx.service.repository.MockPlanRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;


@Service
public class AiDataCleanupService {

    private final ConversationRepository conversationRepository;
    private final ConversationMessageRepository messageRepository;
    private final MockPlanRepository mockPlanRepository;
    private final AgentRunRepository agentRunRepository;
    private final AgentRunOperationRepository agentRunOperationRepository;

    public AiDataCleanupService(ConversationRepository conversationRepository,
                                ConversationMessageRepository messageRepository,
                                MockPlanRepository mockPlanRepository,
                                AgentRunRepository agentRunRepository,
                                AgentRunOperationRepository agentRunOperationRepository) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.mockPlanRepository = mockPlanRepository;
        this.agentRunRepository = agentRunRepository;
        this.agentRunOperationRepository = agentRunOperationRepository;
    }

    @Transactional
    public void deleteByServerId(Long serverId) {
        List<ConversationEntity> conversations = conversationRepository.findByServerIdOrderByIdDesc(serverId);
        for (ConversationEntity conversation : conversations) {
            deleteConversationData(conversation.getId());
            conversationRepository.delete(conversation);
        }
    }

    @Transactional
    public void deleteByConversationId(Long conversationId) {
        deleteConversationData(conversationId);
        conversationRepository.findById(conversationId).ifPresent(conversationRepository::delete);
    }

    private void deleteConversationData(Long conversationId) {
        messageRepository.deleteByConversationId(conversationId);
        mockPlanRepository.deleteByConversationId(conversationId);
        List<Long> runIds = agentRunRepository.findByConversationId(conversationId).stream()
                .map(AgentRunEntity::getId)
                .collect(Collectors.toList());
        if (!runIds.isEmpty()) {
            agentRunOperationRepository.deleteByAgentRunIdIn(runIds);
        }
        agentRunRepository.deleteByConversationId(conversationId);
    }
}
