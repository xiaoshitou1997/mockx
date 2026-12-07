package io.mockx.service.service;

import io.mockx.service.response.llm.MockPlan;
import io.mockx.service.response.llm.MockPlanEndpoint;
import io.mockx.service.response.llm.MockPlanScene;
import io.mockx.service.response.llm.GetMockPlanResponse;
import io.mockx.service.response.llm.MockPlanValidation;
import io.mockx.service.entity.AgentRunEntity;
import io.mockx.service.entity.ConversationEntity;
import io.mockx.service.entity.MockPlanEntity;
import io.mockx.service.enums.AgentRunStatusEnum;
import io.mockx.common.error.Asserts;
import io.mockx.service.repository.AgentRunRepository;
import io.mockx.service.repository.MockPlanRepository;
import io.mockx.service.security.SecurityUtils;
import io.mockx.common.util.JsonUtils;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;
import io.mockx.service.exception.MockPlanErrorCodeEnum;

import io.mockx.service.service.MockPlanValidator;
import io.mockx.service.service.ServerService;

@Service
public class MockPlanService {
    private final MockPlanRepository mockPlanRepository;
    private final AgentRunRepository agentRunRepository;
    private final ServerService serverService;
    private final MockPlanValidator mockPlanValidator;

    public MockPlanService(MockPlanRepository mockPlanRepository, AgentRunRepository agentRunRepository,
                           ServerService serverService, MockPlanValidator mockPlanValidator) {
        this.mockPlanRepository = mockPlanRepository;
        this.agentRunRepository = agentRunRepository;
        this.serverService = serverService;
        this.mockPlanValidator = mockPlanValidator;
    }

    @Transactional
    public GetMockPlanResponse createDraft(ConversationEntity conversation, MockPlan plan) {
        validatePlan(conversation, plan);
        MockPlanEntity entity = new MockPlanEntity();
        entity.setConversationId(conversation.getId());
        entity.setUserId(conversation.getUserId());
        entity.setServerId(conversation.getServerId());
        entity.setEndpointId(conversation.getEndpointId());
        entity.setContentJson(JsonUtils.write(plan));
        return toResponse(mockPlanRepository.save(entity));
    }

    @Transactional(readOnly = true)
    public GetMockPlanResponse findLatest(Long conversationId) {
        return mockPlanRepository.findFirstByConversationIdOrderByIdDesc(conversationId).map(this::toResponse).orElse(null);
    }

    @Transactional(readOnly = true)
    public GetMockPlanResponse getOwned(ConversationEntity conversation, Long planId) {
        return toResponse(ownedPlan(conversation, planId));
    }

    @Transactional
    public void deleteByConversationId(Long conversationId) {
        mockPlanRepository.deleteByConversationId(conversationId);
    }

    public GetMockPlanResponse validate(ConversationEntity conversation, Long planId) {
        MockPlanEntity entity = ownedPlan(conversation, planId);
        MockPlanValidation validation = mockPlanValidator.validate(serverService.getOrThrow(entity.getServerId()), entity.getEndpointId(),
                JsonUtils.read(entity.getContentJson(), MockPlan.class));
        return persistValidation(entity.getId(), validation);
    }

    @Transactional
    public GetMockPlanResponse persistValidation(Long planId, MockPlanValidation validation) {
        MockPlanEntity entity = Asserts.notNull(mockPlanRepository.findById(planId).orElse(null),
                MockPlanErrorCodeEnum.MOCK_PLAN_NOT_FOUND);
        entity.setValidationResultJson(JsonUtils.write(validation));
        return toResponse(mockPlanRepository.save(entity));
    }

    private String derivedStatus(MockPlanEntity entity) {
        AgentRunEntity run = agentRunRepository.findFirstByMockPlanIdOrderByIdDesc(entity.getId()).orElse(null);
        if (run == null || run.getStatus() == AgentRunStatusEnum.CANCELLED) {
            return GetMockPlanResponse.STATUS_DRAFT;
        }
        if (run.getStatus() == AgentRunStatusEnum.RUNNING) {
            return GetMockPlanResponse.STATUS_BUILDING;
        }
        if (run.getStatus() == AgentRunStatusEnum.COMPLETED) {
            return GetMockPlanResponse.STATUS_APPLIED;
        }
        return GetMockPlanResponse.STATUS_FAILED;
    }

    private void validatePlan(ConversationEntity conversation, MockPlan plan) {
        serverService.getOrThrow(conversation.getServerId());
        Asserts.isTrue(plan != null && !CollectionUtils.isEmpty(plan.getEndpoints()),
                MockPlanErrorCodeEnum.MOCK_PLAN_EMPTY);
        for (MockPlanEndpoint endpoint : plan.getEndpoints()) {
            Asserts.isTrue(!CollectionUtils.isEmpty(endpoint.getScenes()), MockPlanErrorCodeEnum.MOCK_PLAN_EMPTY);
            Asserts.isTrue(conversation.getEndpointId() != null
                            || (StringUtils.isNotBlank(endpoint.getName()) && !route(endpoint).isEmpty()),
                    MockPlanErrorCodeEnum.MOCK_PLAN_ENDPOINT_INVALID);
            for (MockPlanScene scene : endpoint.getScenes()) {
                Asserts.isTrue(StringUtils.isNotBlank(scene.getName()) && scene.getResponse() != null,
                        MockPlanErrorCodeEnum.MOCK_PLAN_SCENE_INVALID);
            }
        }
    }

    private MockPlanEntity ownedPlan(ConversationEntity conversation, Long planId) {
        MockPlanEntity entity = Asserts.notNull(mockPlanRepository.findById(planId).orElse(null),
                MockPlanErrorCodeEnum.MOCK_PLAN_NOT_FOUND);
        Asserts.isTrue(conversation.getId().equals(entity.getConversationId())
                        && SecurityUtils.currentUserId().equals(entity.getUserId()),
                MockPlanErrorCodeEnum.MOCK_PLAN_NOT_FOUND);
        return entity;
    }

    private Map<String, Object> route(MockPlanEndpoint endpoint) {
        if (endpoint.getRoute() != null && !endpoint.getRoute().isEmpty()) {
            return new LinkedHashMap<>(endpoint.getRoute());
        }
        Map<String, Object> route = new LinkedHashMap<>();
        route.put("method", endpoint.getMethod());
        route.put("path", endpoint.getPath());
        return route;
    }

    private GetMockPlanResponse toResponse(MockPlanEntity entity) {
        return new GetMockPlanResponse(entity.getId(), derivedStatus(entity),
                JsonUtils.read(entity.getContentJson(), MockPlan.class),
                JsonUtils.read(entity.getValidationResultJson(), MockPlanValidation.class), entity.getCreatedAt(), entity.getUpdatedAt());
    }
}
