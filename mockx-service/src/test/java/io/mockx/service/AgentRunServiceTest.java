package io.mockx.service;

import io.mockx.common.error.ServiceException;
import io.mockx.entity.AgentRunEntity;
import io.mockx.entity.ConversationEntity;
import io.mockx.enums.AgentMode;
import io.mockx.enums.AgentRunStatus;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.repository.AgentRunRepository;
import io.mockx.repository.ConversationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * AgentRunService 单测：覆盖 RUNNING 互斥与状态机创建路径的正常/失败分支。
 * 该 Service 是「同会话并发 Agent 互斥」裁决（2026-09-15）的落点，失败路径必须锁死。
 */
@ExtendWith(MockitoExtension.class)
class AgentRunServiceTest {

    @Mock ConversationRepository conversationRepository;
    @Mock AgentRunRepository agentRunRepository;

    private AgentRunService service() {
        return new AgentRunService(conversationRepository, agentRunRepository);
    }

    private ConversationEntity conversation(long id, long userId, long serverId) {
        ConversationEntity c = new ConversationEntity();
        c.setId(id);
        c.setUserId(userId);
        c.setServerId(serverId);
        return c;
    }

    @Test
    void createRejectsWhenConversationMissing() {
        when(conversationRepository.findByIdForUpdate(9L)).thenReturn(Optional.empty());

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service().create(conversation(9L, 1L, 2L), AgentMode.PLAN, null));

        assertEquals(MockxErrorCodeEnum.AGENT_RUN_NOT_FOUND, ex.getErrorCode());
        verify(agentRunRepository, never()).save(any());
    }

    @Test
    void createRejectsConcurrentRunningRun() {
        when(conversationRepository.findByIdForUpdate(9L)).thenReturn(Optional.of(conversation(9L, 1L, 2L)));
        when(agentRunRepository.existsByConversationIdAndStatus(eq(9L), eq(AgentRunStatus.RUNNING))).thenReturn(true);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service().create(conversation(9L, 1L, 2L), AgentMode.BUILD, null));

        assertEquals(MockxErrorCodeEnum.AGENT_RUN_ACTIVE, ex.getErrorCode());
        verify(agentRunRepository, never()).save(any());
    }

    @Test
    void createPersistsRunningRunWithModeAndPlan() {
        when(conversationRepository.findByIdForUpdate(9L)).thenReturn(Optional.of(conversation(9L, 1L, 2L)));
        when(agentRunRepository.existsByConversationIdAndStatus(eq(9L), eq(AgentRunStatus.RUNNING))).thenReturn(false);
        when(agentRunRepository.save(any(AgentRunEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AgentRunEntity run = service().create(conversation(9L, 1L, 2L), AgentMode.BUILD, 77L);

        assertEquals(AgentRunStatus.RUNNING, run.getStatus());
        assertEquals(AgentMode.BUILD, run.getMode());
        assertEquals(77L, run.getMockPlanId());
        assertEquals(9L, run.getConversationId());
        assertEquals(1L, run.getUserId());
        assertEquals(2L, run.getServerId());
        assertEquals(0, run.getCompletedOperations());
    }

    @Test
    void createPessimisticallyLocksConversationRow() {
        when(conversationRepository.findByIdForUpdate(anyLong())).thenReturn(Optional.of(conversation(9L, 1L, 2L)));
        when(agentRunRepository.save(any(AgentRunEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service().create(conversation(9L, 1L, 2L), AgentMode.PLAN, null);

        // 互斥依赖行级锁：先加锁再判 RUNNING，锁顺序不可退化
        verify(conversationRepository).findByIdForUpdate(9L);
    }
}
