package io.mockx.service;

import io.mockx.entity.AgentRunEntity;
import io.mockx.entity.ConversationEntity;
import io.mockx.repository.AgentRunOperationRepository;
import io.mockx.repository.AgentRunRepository;
import io.mockx.repository.ConversationMessageRepository;
import io.mockx.repository.ConversationRepository;
import io.mockx.repository.MockPlanRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Server 删除时的 AI 域级联清理。
 *
 * conversations / conversation_messages / mock_plans / agent_runs / agent_run_operations
 * 以 server_id 或 conversation_id 关联且没有数据库外键；只删 servers 行会留下无法渲染的
 * 孤儿会话，导致会话分页 total 与实际返回条数不一致（出现空白页）。
 */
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
