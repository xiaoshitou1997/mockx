package io.mockx.service.service;
import org.junit.jupiter.api.BeforeAll;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.SerializationFeature;

import io.mockx.service.response.llm.MockPlan;
import io.mockx.service.response.llm.GetMockPlanResponse;
import io.mockx.service.entity.AgentRunEntity;
import io.mockx.service.entity.ConversationEntity;
import io.mockx.service.entity.MockPlanEntity;
import io.mockx.service.enums.AgentRunStatusEnum;
import io.mockx.service.repository.AgentRunRepository;
import io.mockx.service.repository.MockPlanRepository;
import io.mockx.service.security.UserPrincipal;
import io.mockx.common.util.JsonUtils;
import io.mockx.common.util.MatchUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Collections;
import java.util.Optional;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.assertj.core.api.Assertions.assertThat;
import io.mockx.service.service.MockPlanService;
import io.mockx.service.service.ServerService;

class MockPlanServiceTest {
    @BeforeAll
    static void initMappers() {
        JsonMapper mapper = JsonMapper.builder()
                .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
                .build();
        JsonUtils.setMapperForTesting(mapper);
        MatchUtils.setMapperForTesting(mapper);
    }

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

        when(agentRunRepository.findFirstByMockPlanIdOrderByIdDesc(9L)).thenReturn(Optional.empty());
        assertThat(service.getOwned(conversation, 9L).getStatus()).isEqualTo(GetMockPlanResponse.STATUS_DRAFT);

        assertThat(derived(service, conversation, run(AgentRunStatusEnum.RUNNING), agentRunRepository, 9L)).isEqualTo(GetMockPlanResponse.STATUS_BUILDING);
        assertThat(derived(service, conversation, run(AgentRunStatusEnum.COMPLETED), agentRunRepository, 9L)).isEqualTo(GetMockPlanResponse.STATUS_APPLIED);
        assertThat(derived(service, conversation, run(AgentRunStatusEnum.FAILED), agentRunRepository, 9L)).isEqualTo(GetMockPlanResponse.STATUS_FAILED);
        assertThat(derived(service, conversation, run(AgentRunStatusEnum.CANCELLED), agentRunRepository, 9L)).isEqualTo(GetMockPlanResponse.STATUS_DRAFT);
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

    private static AgentRunEntity run(AgentRunStatusEnum status) {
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
