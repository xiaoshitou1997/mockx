package io.mockx.service.service;

import io.mockx.common.error.ServiceException;
import io.mockx.service.entity.AgentRunEntity;
import io.mockx.service.entity.ConversationEntity;
import io.mockx.service.entity.enums.AgentModeEnum;
import io.mockx.service.entity.enums.AgentRunStatusEnum;
import io.mockx.service.repository.AgentRunRepository;
import io.mockx.service.repository.ConversationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import io.mockx.service.exception.AgentErrorCodeEnum;
import io.mockx.service.service.AgentRunService;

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

        ServiceException ex = catchThrowableOfType(() -> service().create(conversation(9L, 1L, 2L), AgentModeEnum.PLAN, null), ServiceException.class);
        assertThat(ex).isNotNull();

        assertThat(ex.getErrorCode()).isEqualTo(AgentErrorCodeEnum.AGENT_RUN_NOT_FOUND);
        verify(agentRunRepository, never()).save(any());
    }

    @Test
    void createRejectsConcurrentRunningRun() {
        when(conversationRepository.findByIdForUpdate(9L)).thenReturn(Optional.of(conversation(9L, 1L, 2L)));
        when(agentRunRepository.existsByConversationIdAndStatus(eq(9L), eq(AgentRunStatusEnum.RUNNING))).thenReturn(true);

        ServiceException ex = catchThrowableOfType(() -> service().create(conversation(9L, 1L, 2L), AgentModeEnum.BUILD, null), ServiceException.class);
        assertThat(ex).isNotNull();

        assertThat(ex.getErrorCode()).isEqualTo(AgentErrorCodeEnum.AGENT_RUN_ACTIVE);
        verify(agentRunRepository, never()).save(any());
    }

    @Test
    void createPersistsRunningRunWithModeAndPlan() {
        when(conversationRepository.findByIdForUpdate(9L)).thenReturn(Optional.of(conversation(9L, 1L, 2L)));
        when(agentRunRepository.existsByConversationIdAndStatus(eq(9L), eq(AgentRunStatusEnum.RUNNING))).thenReturn(false);
        when(agentRunRepository.save(any(AgentRunEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AgentRunEntity run = service().create(conversation(9L, 1L, 2L), AgentModeEnum.BUILD, 77L);

        assertThat(run.getStatus()).isEqualTo(AgentRunStatusEnum.RUNNING);
        assertThat(run.getMode()).isEqualTo(AgentModeEnum.BUILD);
        assertThat(run.getMockPlanId()).isEqualTo(77L);
        assertThat(run.getConversationId()).isEqualTo(9L);
        assertThat(run.getUserId()).isEqualTo(1L);
        assertThat(run.getServerId()).isEqualTo(2L);
        assertThat(run.getCompletedOperations()).isEqualTo(0);
    }

    @Test
    void createPessimisticallyLocksConversationRow() {
        when(conversationRepository.findByIdForUpdate(anyLong())).thenReturn(Optional.of(conversation(9L, 1L, 2L)));
        when(agentRunRepository.save(any(AgentRunEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service().create(conversation(9L, 1L, 2L), AgentModeEnum.PLAN, null);

        verify(conversationRepository).findByIdForUpdate(9L);
    }
}
