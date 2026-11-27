package io.mockx.service;

import io.mockx.dto.llm.MockPlan;
import io.mockx.dto.llm.MockPlanEndpoint;
import io.mockx.dto.llm.MockPlanScene;
import io.mockx.dto.llm.MockPlanView;
import io.mockx.dto.llm.MockPlanValidation;
import io.mockx.entity.AgentRunEntity;
import io.mockx.entity.ConversationEntity;
import io.mockx.entity.MockPlanEntity;
import io.mockx.enums.AgentRunStatus;
import io.mockx.common.error.ServiceException;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.repository.AgentRunRepository;
import io.mockx.repository.MockPlanRepository;
import io.mockx.security.SecurityUtils;
import io.mockx.util.JsonUtils;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;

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
    public MockPlanView createDraft(ConversationEntity conversation, MockPlan plan) {
        validatePlan(conversation, plan);
        MockPlanEntity entity = new MockPlanEntity();
        entity.setConversationId(conversation.getId());
        entity.setUserId(conversation.getUserId());
        entity.setServerId(conversation.getServerId());
        entity.setEndpointId(conversation.getEndpointId());
        entity.setContentJson(JsonUtils.write(plan));
        return toView(mockPlanRepository.save(entity));
    }

    public MockPlanView latest(Long conversationId) {
        return mockPlanRepository.findFirstByConversationIdOrderByIdDesc(conversationId).map(this::toView).orElse(null);
    }

    public MockPlanView getOwned(ConversationEntity conversation, Long planId) {
        return toView(ownedPlan(conversation, planId));
    }

    @Transactional
    public void deleteByConversationId(Long conversationId) {
        mockPlanRepository.deleteByConversationId(conversationId);
    }

    @Transactional
    public MockPlanView validate(ConversationEntity conversation, Long planId) {
        MockPlanEntity entity = ownedPlan(conversation, planId);
        MockPlanValidation validation = mockPlanValidator.validate(serverService.getOrThrow(entity.getServerId()), entity.getEndpointId(),
                JsonUtils.read(entity.getContentJson(), MockPlan.class));
        entity.setValidationResultJson(JsonUtils.write(validation));
        return toView(mockPlanRepository.save(entity));
    }

    /**
     * 展示状态从最新关联 BUILD run 派生（MockPlan 自 V2.7 起无状态机）：
     * RUNNING→BUILDING；COMPLETED→APPLIED；FAILED→FAILED；无 run 或 CANCELLED→DRAFT（待执行/可重新执行）。
     */
    private String derivedStatus(MockPlanEntity entity) {
        AgentRunEntity run = agentRunRepository.findFirstByMockPlanIdOrderByIdDesc(entity.getId()).orElse(null);
        if (run == null || run.getStatus() == AgentRunStatus.CANCELLED) return MockPlanView.STATUS_DRAFT;
        if (run.getStatus() == AgentRunStatus.RUNNING) return MockPlanView.STATUS_BUILDING;
        if (run.getStatus() == AgentRunStatus.COMPLETED) return MockPlanView.STATUS_APPLIED;
        return MockPlanView.STATUS_FAILED;
    }

    private void validatePlan(ConversationEntity conversation, MockPlan plan) {
        serverService.getOrThrow(conversation.getServerId());
        if (plan == null || CollectionUtils.isEmpty(plan.getEndpoints())) {
            throw new ServiceException(MockxErrorCodeEnum.MOCK_PLAN_EMPTY);
        }
        for (MockPlanEndpoint endpoint : plan.getEndpoints()) {
            if (CollectionUtils.isEmpty(endpoint.getScenes())) {
                throw new ServiceException(MockxErrorCodeEnum.MOCK_PLAN_EMPTY);
            }
            if (conversation.getEndpointId() == null && (StringUtils.isBlank(endpoint.getName()) || route(endpoint).isEmpty())) {
                throw new ServiceException(MockxErrorCodeEnum.MOCK_PLAN_INVALID);
            }
            for (MockPlanScene scene : endpoint.getScenes()) {
                if (StringUtils.isBlank(scene.getName()) || scene.getResponse() == null) {
                    throw new ServiceException(MockxErrorCodeEnum.MOCK_PLAN_INVALID);
                }
            }
        }
    }

    private MockPlanEntity ownedPlan(ConversationEntity conversation, Long planId) {
        MockPlanEntity entity = mockPlanRepository.findById(planId)
                .orElseThrow(() -> new ServiceException(MockxErrorCodeEnum.MOCK_PLAN_NOT_FOUND));
        if (!conversation.getId().equals(entity.getConversationId())
                || !SecurityUtils.currentUserId().equals(entity.getUserId())) {
            throw new ServiceException(MockxErrorCodeEnum.MOCK_PLAN_NOT_FOUND);
        }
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

    private MockPlanView toView(MockPlanEntity entity) {
        return new MockPlanView(entity.getId(), derivedStatus(entity),
                JsonUtils.read(entity.getContentJson(), MockPlan.class),
                JsonUtils.read(entity.getValidationResultJson(), MockPlanValidation.class), entity.getCreatedAt(), entity.getUpdatedAt());
    }
}
