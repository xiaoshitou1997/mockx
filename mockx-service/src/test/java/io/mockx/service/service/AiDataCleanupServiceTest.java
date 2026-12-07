package io.mockx.service.service;

import io.mockx.service.entity.AgentRunEntity;
import io.mockx.service.entity.ConversationEntity;
import io.mockx.service.repository.AgentRunOperationRepository;
import io.mockx.service.repository.AgentRunRepository;
import io.mockx.service.repository.ConversationMessageRepository;
import io.mockx.service.repository.ConversationRepository;
import io.mockx.service.repository.MockPlanRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import io.mockx.service.service.AiDataCleanupService;

@ExtendWith(MockitoExtension.class)
class AiDataCleanupServiceTest {

    @Mock ConversationRepository conversationRepository;
    @Mock ConversationMessageRepository messageRepository;
    @Mock MockPlanRepository mockPlanRepository;
    @Mock AgentRunRepository agentRunRepository;
    @Mock AgentRunOperationRepository agentRunOperationRepository;

    private AiDataCleanupService service() {
        return new AiDataCleanupService(conversationRepository, messageRepository, mockPlanRepository,
                agentRunRepository, agentRunOperationRepository);
    }

    @Test
    void deleteByServerIdRemovesConversationsMessagesPlansRunsAndOperations() {
        ConversationEntity withRun = conversation(10L);
        ConversationEntity withoutRun = conversation(11L);
        when(conversationRepository.findByServerIdOrderByIdDesc(5L))
                .thenReturn(Arrays.asList(withRun, withoutRun));
        List<AgentRunEntity> runs = Collections.singletonList(run(1L));
        when(agentRunRepository.findByConversationId(10L)).thenReturn(runs);
        when(agentRunRepository.findByConversationId(11L)).thenReturn(Collections.emptyList());

        service().deleteByServerId(5L);

        verify(messageRepository).deleteByConversationId(10L);
        verify(messageRepository).deleteByConversationId(11L);
        verify(mockPlanRepository).deleteByConversationId(10L);
        verify(mockPlanRepository).deleteByConversationId(11L);
        verify(agentRunOperationRepository).deleteByAgentRunIdIn(Collections.singletonList(1L));
        verify(agentRunRepository).deleteByConversationId(10L);
        verify(agentRunRepository).deleteByConversationId(11L);
        verify(conversationRepository).delete(withRun);
        verify(conversationRepository).delete(withoutRun);
    }

    @Test
    void deleteByServerIdWithoutConversationsTouchesNothing() {
        when(conversationRepository.findByServerIdOrderByIdDesc(5L)).thenReturn(Collections.emptyList());

        service().deleteByServerId(5L);

        verify(messageRepository, never()).deleteByConversationId(org.mockito.ArgumentMatchers.anyLong());
        verify(agentRunOperationRepository, never())
                .deleteByAgentRunIdIn(org.mockito.ArgumentMatchers.anyList());
    }

    private ConversationEntity conversation(Long id) {
        ConversationEntity conversation = new ConversationEntity();
        conversation.setId(id);
        return conversation;
    }

    private AgentRunEntity run(Long id) {
        AgentRunEntity run = new AgentRunEntity();
        run.setId(id);
        return run;
    }
}
