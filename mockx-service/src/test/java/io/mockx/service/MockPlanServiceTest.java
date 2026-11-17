package io.mockx.service;

import io.mockx.dto.llm.MockPlan;
import io.mockx.dto.llm.MockPlanView;
import io.mockx.entity.AgentRunEntity;
import io.mockx.entity.ConversationEntity;
import io.mockx.entity.MockPlanEntity;
import io.mockx.enums.AgentRunStatus;
import io.mockx.repository.AgentRunRepository;
import io.mockx.repository.MockPlanRepository;
import io.mockx.security.UserPrincipal;
import io.mockx.util.JsonUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Collections;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MockPlanServiceTest {
    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void displayStatusIsDerivedFromLatestBuildRun() {
        MockPlanRepository repository = mock(MockPlanRepository.class);
        AgentRunRepository agentRunRepository = mock(AgentRunRepository.class);
        MockPlanService service = new MockPlanService(repository, agentRunRepository, mock(ServerService.class), null);
        ConversationEntity conversation = conversation();
        when(repository.findById(9L)).thenReturn(Optional.of(plan(9L, conversation)));
        authenticate();

        // 无 BUILD run → 待执行
        when(agentRunRepository.findFirstByMockPlanIdOrderByIdDesc(9L)).thenReturn(Optional.empty());
        assertEquals(MockPlanView.STATUS_DRAFT, service.getOwned(conversation, 9L).getStatus());

        // 最新 run 状态逐一映射；CANCELLED 回到待执行（可重新执行）
        assertEquals(MockPlanView.STATUS_BUILDING,
                derived(service, conversation, run(AgentRunStatus.RUNNING), agentRunRepository, 9L));
        assertEquals(MockPlanView.STATUS_APPLIED,
                derived(service, conversation, run(AgentRunStatus.COMPLETED), agentRunRepository, 9L));
        assertEquals(MockPlanView.STATUS_FAILED,
                derived(service, conversation, run(AgentRunStatus.FAILED), agentRunRepository, 9L));
        assertEquals(MockPlanView.STATUS_DRAFT,
                derived(service, conversation, run(AgentRunStatus.CANCELLED), agentRunRepository, 9L));
    }

    private String derived(MockPlanService service, ConversationEntity conversation, AgentRunEntity run,
                           AgentRunRepository agentRunRepository, long planId) {
        when(agentRunRepository.findFirstByMockPlanIdOrderByIdDesc(planId)).thenReturn(Optional.of(run));
        return service.getOwned(conversation, planId).getStatus();
    }

    private static MockPlanEntity plan(long id, ConversationEntity conversation) {
        MockPlanEntity entity = new MockPlanEntity();
        entity.setId(id);
        entity.setConversationId(conversation.getId());
        entity.setUserId(conversation.getUserId());
        entity.setServerId(conversation.getServerId());
        entity.setContentJson(JsonUtils.write(new MockPlan("Create cancellation mock", Collections.emptyList())));
        return entity;
    }

    private static AgentRunEntity run(AgentRunStatus status) {
        AgentRunEntity run = new AgentRunEntity();
        run.setStatus(status);
        return run;
    }

    private static ConversationEntity conversation() {
        ConversationEntity conversation = new ConversationEntity();
        conversation.setId(6L);
        conversation.setUserId(3L);
        conversation.setServerId(4L);
        return conversation;
    }

    private static void authenticate() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(new UserPrincipal(3L, "user", null), null));
    }
}
