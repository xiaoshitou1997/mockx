package io.mockx.service.service;

import io.mockx.service.response.llm.PageMessageItem;
import io.mockx.service.response.llm.GetUserConversationResp;
import io.mockx.service.response.llm.ExecuteMockPlanResp;
import io.mockx.service.response.llm.CreateConversationResp;
import io.mockx.service.response.llm.ChatResp;
import org.springframework.util.CollectionUtils;
import io.mockx.common.web.PageResp;
import io.mockx.service.response.llm.GetAgentRunResp;
import io.mockx.service.response.llm.MockPlan;
import io.mockx.service.response.llm.GetMockPlanResp;
import io.mockx.service.response.llm.AgentRunOperation;
import io.mockx.service.request.llm.ChatReq;
import io.mockx.service.response.llm.PageConversationItem;
import io.mockx.service.request.llm.CreateConversationReq;
import io.mockx.service.response.llm.PageMessageItem;
import io.mockx.service.response.llm.MessageAttachment;
import io.mockx.service.request.llm.UpdateConversationReq;
import io.mockx.service.response.llm.PageUserConversationItem;
import io.mockx.service.config.LlmProperties;
import io.mockx.service.entity.ConversationEntity;
import io.mockx.service.entity.AgentRunEntity;
import io.mockx.service.entity.AgentRunOperationEntity;
import io.mockx.service.entity.ConversationMessageEntity;
import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.entity.enums.AttachmentParseStatusEnum;
import io.mockx.service.entity.enums.AgentRunStatusEnum;
import io.mockx.service.entity.enums.AgentModeEnum;
import io.mockx.service.entity.enums.MessageRoleEnum;
import io.mockx.service.entity.enums.AgentRunOperationStatusEnum;
import io.mockx.service.entity.enums.ConversationStatusEnum;
import io.mockx.common.error.ServiceException;
import io.mockx.common.error.Asserts;
import io.mockx.common.error.CommonErrorCodeEnum;
import io.mockx.service.repository.ConversationMessageRepository;
import io.mockx.service.repository.AgentRunRepository;
import io.mockx.service.repository.AgentRunOperationRepository;
import io.mockx.service.repository.ConversationRepository;
import io.mockx.service.repository.AttachmentRepository;
import io.mockx.service.repository.EndpointRepository;
import io.mockx.service.service.security.SecurityUtils;
import io.mockx.service.entity.AttachmentEntity;
import io.mockx.common.util.JsonUtils;
import io.mockx.common.util.PageUtils;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Base64;
import java.util.stream.Collectors;

import java.util.Set;
import io.mockx.service.exception.AgentErrorCodeEnum;
import io.mockx.service.exception.ConversationErrorCodeEnum;
import io.mockx.service.exception.EndpointErrorCodeEnum;
import io.mockx.service.exception.MessageErrorCodeEnum;
import io.mockx.service.exception.MockPlanErrorCodeEnum;
import io.mockx.service.integration.llm.LlmClient;
import io.mockx.service.service.AgentRunService;
import io.mockx.service.service.AgentToolExecution;
import io.mockx.service.service.AttachmentService;
import io.mockx.service.service.AttachmentUploadRequest;
import io.mockx.service.service.ChatWithAttachmentsRequest;

import io.mockx.service.service.EndpointService;
import io.mockx.service.service.MockPlanService;
import io.mockx.service.service.AgentToolHandler;
import io.mockx.service.service.PromptTemplateRegistry;
import io.mockx.service.service.PromptVariable;
import io.mockx.service.service.ServerService;
@Service
public class ConversationService {

    private static final Logger log = LoggerFactory.getLogger(ConversationService.class);
    private final ConversationRepository conversationRepository;
    private final ConversationMessageRepository messageRepository;
    private final AttachmentRepository attachmentRepository;
    private final EndpointRepository endpointRepository;
    private final ServerService serverService;
    private final LlmClient client;
    private final EndpointService endpointService;
    private final SceneService sceneService;
    private final AttachmentService attachmentService;
    private final LlmProperties llmProperties;
    private final AgentToolHandler agentTools;
    private final AgentRunRepository agentRunRepository;
    private final AgentRunService agentRunService;
    private final AgentRunOperationRepository agentRunOperationRepository;
    private final PromptTemplateRegistry promptTemplateRegistry;
    private final MockPlanService mockPlanService;

    public ConversationService(ConversationRepository conversationRepository,
                               ConversationMessageRepository messageRepository,
                               AttachmentRepository attachmentRepository,
                               EndpointRepository endpointRepository,
                               ServerService serverService,
                               LlmClient client,
                               EndpointService endpointService,
                               SceneService sceneService,
                               AttachmentService attachmentService,
                               LlmProperties llmProperties,
                               AgentToolHandler agentTools,
                               AgentRunRepository agentRunRepository,
                               AgentRunService agentRunService,
                               AgentRunOperationRepository agentRunOperationRepository,
                               PromptTemplateRegistry promptTemplateRegistry,
                               MockPlanService mockPlanService) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.attachmentRepository = attachmentRepository;
        this.endpointRepository = endpointRepository;
        this.serverService = serverService;
        this.client = client;
        this.endpointService = endpointService;
        this.sceneService = sceneService;
        this.attachmentService = attachmentService;
        this.llmProperties = llmProperties;
        this.agentTools = agentTools;
        this.agentRunRepository = agentRunRepository;
        this.agentRunService = agentRunService;
        this.agentRunOperationRepository = agentRunOperationRepository;
        this.promptTemplateRegistry = promptTemplateRegistry;
        this.mockPlanService = mockPlanService;
    }

    @Transactional
    public CreateConversationResp createConversation(Long serverId, Long endpointId, CreateConversationReq request) {
        Long resolvedServerId = serverId;
        Long resolvedEndpointId = endpointId != null ? endpointId : request.getEndpointId();
        if (resolvedEndpointId != null) {
            EndpointEntity endpoint = endpointService.getOrThrow(resolvedEndpointId);
            resolvedServerId = endpoint.getServerId();
            Asserts.isTrue(serverId == null || serverId.equals(resolvedServerId),
                    EndpointErrorCodeEnum.ENDPOINT_NOT_BELONG_TO_SERVER);
        } else {
            Asserts.isTrue(resolvedServerId != null, EndpointErrorCodeEnum.NEED_SERVER_OR_ENDPOINT);
            serverService.getOrThrow(resolvedServerId);
        }
        ConversationEntity entity = new ConversationEntity();
        entity.setUserId(SecurityUtils.currentUserId());
        entity.setServerId(resolvedServerId);
        entity.setEndpointId(resolvedEndpointId);
        entity.setTitle(request.getTitle());
        ConversationEntity saved = conversationRepository.save(entity);
        return new CreateConversationResp(saved.getId());
    }

    private static final int MAX_AGENT_TOOL_ROUNDS = 24;

    @Transactional(readOnly = true)
    public PageResp<PageConversationItem> pageConversations(Long serverId, long page, long size) {
        serverService.getOrThrow(serverId);
        Pageable pageable = PageUtils.of(page, size, Sort.by(Sort.Direction.DESC, "id"));
        var result = conversationRepository
                .findByServerIdAndUserId(serverId, SecurityUtils.currentUserId(), pageable);
        return PageResp.of(result, this::toResponse);
    }

    @Transactional(readOnly = true)
    public GetUserConversationResp getUserConversation(Long conversationId) {
        UserConversationView view = currentUserConversationView(conversationId);
        return new GetUserConversationResp(view.id(), view.serverId(), view.serverName(), view.endpointId(), view.endpointName(), view.title(), view.status(), view.createdAt(), view.updatedAt());
    }

    private UserConversationView currentUserConversationView(Long conversationId) {
        ConversationEntity conversation = conversationForCurrentUser(conversationId);
        Map<Long, String> endpointNames = conversation.getEndpointId() == null ? Collections.<Long, String>emptyMap()
                : endpointRepository.findById(conversation.getEndpointId())
                .map(endpoint -> Collections.singletonMap(endpoint.getId(), endpoint.getName()))
                .orElse(Collections.<Long, String>emptyMap());
        Map<Long, String> serverNames = conversation.getServerId() == null ? Collections.<Long, String>emptyMap()
                : serverService.resolveNamesByIds(Set.of(conversation.getServerId()));
        return Asserts.notNull(userConversationView(conversation, endpointNames, serverNames),
                ConversationErrorCodeEnum.CONVERSATION_SERVER_NOT_FOUND);
    }

    @Transactional(readOnly = true)
    public PageResp<PageUserConversationItem> pageUserConversations(long page, long size, String keyword,
                                                                   ConversationStatusEnum status) {
        Pageable pageable = PageUtils.of(page, size, Sort.by(Sort.Direction.DESC, "id"));
        var result = conversationRepository
                .searchByUserId(SecurityUtils.currentUserId(), StringUtils.trimToEmpty(keyword), status, pageable);
        List<Long> endpointIds = result.getContent().stream().map(ConversationEntity::getEndpointId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, String> endpointNames = endpointIds.isEmpty() ? Collections.<Long, String>emptyMap()
                : endpointRepository.findAllById(endpointIds).stream()
                .collect(Collectors.toMap(EndpointEntity::getId, EndpointEntity::getName));
        Map<Long, String> serverNames = serverService.resolveNamesByIds(result.getContent().stream()
                .map(ConversationEntity::getServerId).filter(Objects::nonNull).collect(Collectors.toSet()));
        List<PageUserConversationItem> views = result.getContent().stream()
                .map(conversation -> userConversationView(conversation, endpointNames, serverNames))
                .filter(Objects::nonNull).map(this::toItem).collect(Collectors.toList());
        return PageResp.of(result.getNumber() + 1, result.getSize(), result.getTotalElements(), views);
    }

    @Transactional
    public void rename(Long conversationId, UpdateConversationReq request) {
        ConversationEntity conversation = conversationForCurrentUser(conversationId);
        conversation.setTitle(request.getTitle().trim());
        conversationRepository.save(conversation);

    }

    @Transactional
    public void archive(Long conversationId) {
        updateStatus(conversationId, ConversationStatusEnum.ARCHIVED);
    }

    @Transactional
    public void restore(Long conversationId) {
        updateStatus(conversationId, ConversationStatusEnum.ACTIVE);
    }

    @Transactional
    public void delete(Long conversationId) {
        deleteCascade(conversationForCurrentUser(conversationId));
    }

    
    @Transactional
    public void deleteByServer(Long serverId) {
        for (ConversationEntity conversation : conversationRepository.findByServerId(serverId)) {
            deleteCascade(conversation);
        }
    }

    
    private void deleteCascade(ConversationEntity conversation) {
        attachmentService.deleteConversationAttachments(conversation.getId());
        messageRepository.deleteByConversationId(conversation.getId());
        mockPlanService.deleteByConversationId(conversation.getId());
        List<Long> runIds = agentRunRepository.findByConversationId(conversation.getId()).stream()
                .map(AgentRunEntity::getId)
                .collect(Collectors.toList());
        if (!runIds.isEmpty()) {
            agentRunOperationRepository.deleteByAgentRunIdIn(runIds);
        }
        agentRunRepository.deleteByConversationId(conversation.getId());
        conversationRepository.delete(conversation);
    }

    private UserConversationView updateStatus(Long conversationId, ConversationStatusEnum status) {
        ConversationEntity conversation = conversationForCurrentUser(conversationId);
        conversation.setStatus(status);
        conversationRepository.save(conversation);
        return currentUserConversationView(conversationId);
    }

    private UserConversationView userConversationView(ConversationEntity conversation, Map<Long, String> endpointNames,
                                                       Map<Long, String> serverNames) {
        String serverName = serverNames.get(conversation.getServerId());
        if (serverName == null) {
            return null;
        }
        return new UserConversationView(conversation.getId(), conversation.getServerId(),
                serverName, conversation.getEndpointId(),
                conversation.getEndpointId() == null ? null : endpointNames.get(conversation.getEndpointId()),
                conversation.getTitle(), conversation.getStatus(), conversation.getCreatedAt(), conversation.getUpdatedAt());
    }

    
    private record UserConversationView(Long id, Long serverId, String serverName, Long endpointId,
                                        String endpointName, String title, ConversationStatusEnum status,
                                        Instant createdAt, Instant updatedAt) {
    }

    private PageUserConversationItem toItem(UserConversationView view) {
        return new PageUserConversationItem(view.id(), view.serverId(), view.serverName(), view.endpointId(),
                view.endpointName(), view.title(), view.status(), view.createdAt(), view.updatedAt());
    }

    public ChatResp chat(Long conversationId, ChatReq request) {
        ConversationEntity conversation = activeConversationForCurrentUser(conversationId);
        saveMessage(conversation, MessageRoleEnum.USER, request.getContent());
        ConversationMessageEntity message = completeChat(conversation, request.getMode());
        return new ChatResp(message.getId(), message.getAgentRunId(), message.getRole().wireValue(), message.getContent(), attachmentsOf(message));
    }

    public ChatResp chatWithAttachments(Long conversationId, String content, List<MultipartFile> files, AgentModeEnum mode) {
        return chatWithAttachments(new ChatWithAttachmentsRequest(conversationId, content, files, mode));
    }

    public ChatResp chatWithAttachments(ChatWithAttachmentsRequest request) {
        Asserts.isTrue(StringUtils.isNotBlank(request.content()) || !CollectionUtils.isEmpty(request.files()),
                MessageErrorCodeEnum.MESSAGE_OR_ATTACHMENT_REQUIRED);
        ConversationEntity conversation = activeConversationForCurrentUser(request.conversationId());
        ConversationMessageEntity message = saveMessage(conversation, MessageRoleEnum.USER,
                StringUtils.defaultIfBlank(request.content(), ""));
        if (!CollectionUtils.isEmpty(request.files())) {
            attachmentService.uploadConversationAttachments(new AttachmentUploadRequest(conversation.getServerId(),
                    conversation.getId(), message.getId(), request.files()));
        }
        ConversationMessageEntity assistant = completeChat(conversation, request.mode());
        return new ChatResp(assistant.getId(), assistant.getAgentRunId(), assistant.getRole().wireValue(), assistant.getContent(), attachmentsOf(assistant));
    }


    @Transactional(readOnly = true)
    public GetAgentRunResp findLatestAgentRun(Long conversationId) {
        conversationForCurrentUser(conversationId);
        return agentRunRepository.findFirstByConversationIdOrderByIdDesc(conversationId)
                .map(this::toResponse).orElse(null);
    }

    @Transactional(readOnly = true)
    public GetMockPlanResp findLatestMockPlan(Long conversationId) {
        conversationForCurrentUser(conversationId);
        return mockPlanService.findLatest(conversationId);
    }

    public GetMockPlanResp validateMockPlan(Long conversationId, Long planId) {
        return mockPlanService.validate(activeConversationForCurrentUser(conversationId), planId);
    }

    public ExecuteMockPlanResp executeMockPlan(Long conversationId, Long planId) {
        ConversationEntity conversation = activeConversationForCurrentUser(conversationId);
        GetMockPlanResp plan = mockPlanService.getOwned(conversation, planId);
        String instruction = promptTemplateRegistry.render(PromptTemplateRegistry.AGENT_APPROVED_PLAN,
                new PromptVariable("PLAN", JsonUtils.write(plan.getPlan())));
        ConversationMessageEntity assistant = completeChat(conversation, AgentModeEnum.BUILD, instruction, plan.getId());
        // plan 契约对账：BUILD run 可能只落端点漏场景（2026-12-21 delegate 实测）——确定性补齐，不依赖 agent 自觉
        reconcilePlanScenes(conversation.getServerId(), plan.getPlan());
        return new ExecuteMockPlanResp(assistant.getId(), assistant.getAgentRunId(), assistant.getRole().wireValue(), assistant.getContent(), attachmentsOf(assistant));
    }

    /** 对照 plan 的 scenes 定义补齐落地缺口：同名场景存在即跳过（保守，不覆盖人工改动）；响应缺失的场景不建。 */
    private void reconcilePlanScenes(Long serverId, io.mockx.service.response.llm.MockPlan plan) {
        if (plan == null || plan.getEndpoints() == null) {
            return;
        }
        Map<String, io.mockx.service.response.endpoint.PageEndpointItem> actualByName = new LinkedHashMap<>();
        for (io.mockx.service.response.endpoint.PageEndpointItem item : endpointService.pageByServer(serverId, 1, 200).getItems()) {
            actualByName.putIfAbsent(item.getName(), item);
        }
        for (io.mockx.service.response.llm.MockPlanEndpoint pe : plan.getEndpoints()) {
            if (pe.getScenes() == null || pe.getScenes().isEmpty() || pe.getName() == null) {
                continue;
            }
            var actual = actualByName.get(pe.getName());
            if (actual == null) {
                continue;
            }
            Set<String> existing = sceneService.listByEndpoint(actual.getId()).stream()
                    .map(io.mockx.service.response.scene.PageSceneItem::getName)
                    .collect(Collectors.toSet());
            for (io.mockx.service.response.llm.MockPlanScene ps : pe.getScenes()) {
                if (ps.getName() == null || ps.getResponse() == null || existing.contains(ps.getName())) {
                    continue;
                }
                io.mockx.service.request.scene.CreateSceneReq req = new io.mockx.service.request.scene.CreateSceneReq();
                req.setName(ps.getName());
                req.setCondition(ps.getCondition() == null ? new LinkedHashMap<>() : ps.getCondition());
                req.setPriority(ps.getPriority() == null ? 0 : ps.getPriority());
                req.setResponsePayload(ps.getResponse());
                sceneService.create(actual.getId(), req);
            }
        }
    }

    @Transactional
    public void cancelAgentRun(Long conversationId, Long runId) {
        activeConversationForCurrentUser(conversationId);
        AgentRunEntity run = Asserts.notNull(agentRunRepository.findByIdAndConversationId(runId, conversationId).orElse(null),
                AgentErrorCodeEnum.AGENT_RUN_NOT_FOUND);
        Asserts.isTrue(run.getStatus() == AgentRunStatusEnum.RUNNING, AgentErrorCodeEnum.AGENT_RUN_NOT_CANCELLABLE);
        run.setStatus(AgentRunStatusEnum.CANCELLED);
        agentRunRepository.save(run);
    }

    private ConversationMessageEntity completeChat(ConversationEntity conversation, AgentModeEnum mode) {
        return completeChat(conversation, mode, null, null);
    }

    private ConversationMessageEntity completeChat(ConversationEntity conversation, String continuationInstruction) {
        return completeChat(conversation, AgentModeEnum.PLAN, continuationInstruction, null);
    }

    private ConversationMessageEntity completeChat(ConversationEntity conversation, AgentModeEnum mode, String continuationInstruction,
                                     Long mockPlanId) {
        AgentRunEntity run = createRun(conversation, mode == null ? AgentModeEnum.PLAN : mode, mockPlanId);
        AgentResult result;
        try {
            List<ConversationTurn> history = conversationHistory(conversation, run.getMode());
            if (StringUtils.isNotBlank(continuationInstruction)) {
                ConversationTurn instruction = new ConversationTurn();
                instruction.setRole(MessageRoleEnum.USER.wireValue());
                instruction.setContent(continuationInstruction);
                history.add(instruction);
            }
            result = runAgentLoop(conversation, history, run);
        } catch (RuntimeException ex) {
            run.setStatus(AgentRunStatusEnum.FAILED);
            if (ex instanceof ServiceException biz) {
                run.setErrorCode(String.valueOf(biz.getErrorCode().getCode()));
                run.setErrorMessage(biz.getMessage());
            } else {
                log.error("Agent run failed unexpectedly: runId={}", run.getId(), ex);
                run.setErrorCode(String.valueOf(CommonErrorCodeEnum.COMMON_INTERNAL_ERROR.getCode()));
                run.setErrorMessage(CommonErrorCodeEnum.COMMON_INTERNAL_ERROR.getMessage());
            }
            agentRunRepository.save(run);
            throw ex;
        }
        return finishRun(conversation, run, result);
    }

    private ConversationMessageEntity finishRun(ConversationEntity conversation, AgentRunEntity run, AgentResult result) {
        run.setCompletedOperations(run.getCompletedOperations() + result.toolCallCount);
        run.setSummary(result.getReply());
        if (!result.isCancelled()) {
            run.setStatus(AgentRunStatusEnum.COMPLETED);
        }
        agentRunRepository.save(run);
        return saveMessage(conversation, run.getId(), MessageRoleEnum.ASSISTANT, result.getReply());
    }

    private AgentResult runAgentLoop(ConversationEntity conversation, List<ConversationTurn> history, AgentRunEntity run) {
        List<ToolSpec> tools = agentTools.toolDefinitions(run.getMode(), conversation.getEndpointId() != null);
        AgentResult result = new AgentResult();
        for (int round = 0; round < MAX_AGENT_TOOL_ROUNDS; round++) {
            if (isRunCancelled(run)) {
                result.setCancelled(true);
                return result;
            }
            AgentTurnResult llmMessage = client.chatWithTools(history, tools);
            String content = llmMessage.content();
            List<TurnToolCall> toolCalls = llmMessage.toolCalls();
            if (toolCalls == null || toolCalls.isEmpty()) {
                result.setReply(content);
                return result;
            }
            history.add(assistantTurn(content, toolCalls));
            if (!executeToolCalls(conversation, history, run, result, toolCalls)) {
                result.setCancelled(true);
                return result;
            }
        }
        throw Asserts.fail(AgentErrorCodeEnum.AGENT_LOOP_LIMIT_EXCEEDED);
    }

    private ConversationTurn assistantTurn(String content, List<TurnToolCall> toolCalls) {
        ConversationTurn assistantMsg = new ConversationTurn();
        assistantMsg.setRole(MessageRoleEnum.ASSISTANT.wireValue());
        assistantMsg.setContent(content == null || content.isEmpty() ? null : content);
        assistantMsg.setToolCalls(toolCalls);
        return assistantMsg;
    }

    private boolean executeToolCalls(ConversationEntity conversation, List<ConversationTurn> history, AgentRunEntity run,
                                     AgentResult result, List<TurnToolCall> toolCalls) {
        for (TurnToolCall toolCall : toolCalls) {
            if (isRunCancelled(run)) {
                return false;
            }
            ToolOutcome outcome = executeToolCall(conversation, run, result, toolCall);
            completeOperation(outcome.operation(), outcome.status(), outcome.result());
            result.toolCallCount++;
            addToolResult(history, toolCall.id(), outcome.result());
        }
        return true;
    }

    private ToolOutcome executeToolCall(ConversationEntity conversation, AgentRunEntity run, AgentResult result,
                                        TurnToolCall toolCall) {
        String toolCallId = toolCall.id();
        String fnName = toolCall.name();
        String fnArgs = toolCall.arguments();
        AgentRunOperationEntity operation = startOperation(run, result.toolCallCount + 1, fnName, toolCallId, fnArgs);
        if (AgentToolHandler.SUBMIT_MOCK_PLAN.equals(fnName)) {
            return new ToolOutcome(operation, fnName, submitMockPlanResult(conversation, fnArgs));
        }
        if (run.getMode() != AgentModeEnum.BUILD) {
            String blocked = JsonUtils.write(ToolExecutionResult.fail(
                    promptTemplateRegistry.get(PromptTemplateRegistry.AGENT_PLAN_MODE_BLOCKED)));
            return new ToolOutcome(operation, fnName, blocked, AgentRunOperationStatusEnum.BLOCKED);
        }
        Map<String, Object> parsedArgs = parseToolArguments(fnArgs);
        if (parsedArgs == null) {
            String invalid = JsonUtils.write(ToolExecutionResult.fail(
                    String.valueOf(AgentErrorCodeEnum.TOOL_ARGUMENTS_INVALID.getCode())));
            return new ToolOutcome(operation, fnName, invalid, AgentRunOperationStatusEnum.FAILED);
        }
        String toolResult = agentTools.execute(new AgentToolExecution(fnName, parsedArgs,
                conversation.getServerId(), conversation.getEndpointId()));
        AgentRunOperationStatusEnum status = isToolFailure(toolResult)
                ? AgentRunOperationStatusEnum.FAILED : AgentRunOperationStatusEnum.COMPLETED;
        return new ToolOutcome(operation, fnName, toolResult, status);
    }

    private String submitMockPlanResult(ConversationEntity conversation, String fnArgs) {
        try {
            GetMockPlanResp plan = submitMockPlan(conversation, fnArgs);
            return JsonUtils.write(ToolExecutionResult.ok(plan));
        } catch (ServiceException biz) {
            return JsonUtils.write(ToolExecutionResult.fail(String.valueOf(biz.getErrorCode().getCode())));
        } catch (RuntimeException e) {
            log.error("Mock plan submission failed: conversationId={}", conversation.getId(), e);
            return JsonUtils.write(ToolExecutionResult.fail(String.valueOf(CommonErrorCodeEnum.COMMON_INTERNAL_ERROR.getCode())));
        }
    }

    private Map<String, Object> parseToolArguments(String fnArgs) {
        try {
            return fnArgs.trim().isEmpty() ? new LinkedHashMap<>() : JsonUtils.readMap(fnArgs);
        } catch (Exception e) {
            return null;
        }
    }

    private record ToolOutcome(AgentRunOperationEntity operation, String toolName, String result,
                               AgentRunOperationStatusEnum status) {

        ToolOutcome(AgentRunOperationEntity operation, String toolName, String result) {
            this(operation, toolName, result, AgentRunOperationStatusEnum.COMPLETED);
        }
    }

    private boolean isRunCancelled(AgentRunEntity run) {
        if (run.getStatus() == AgentRunStatusEnum.CANCELLED) {
            return true;
        }
        return run.getId() != null && agentRunRepository.findById(run.getId())
                .map(stored -> stored.getStatus() == AgentRunStatusEnum.CANCELLED).orElse(false);
    }

    private void addToolResult(List<ConversationTurn> history, String toolCallId, String toolResult) {
        ConversationTurn toolResultMsg = new ConversationTurn();
        toolResultMsg.setRole(MessageRoleEnum.TOOL.wireValue());
        toolResultMsg.setToolCallId(toolCallId);
        toolResultMsg.setContent(toolResult);
        history.add(toolResultMsg);
    }

    @Transactional(readOnly = true)
    public PageResp<PageMessageItem> pageMessages(Long conversationId, long page, long size) {
        conversationForCurrentUser(conversationId);
        var result = messageRepository.findByConversationIdOrderByIdDesc(conversationId, PageUtils.of(page, size));
        List<ConversationMessageEntity> messages = result.getContent();
        Long userId = SecurityUtils.currentUserId();
        Map<Long, List<MessageAttachment>> attachmentsByMessage = new HashMap<>();
        if (!messages.isEmpty()) {
            List<Long> messageIds = messages.stream().map(ConversationMessageEntity::getId).collect(Collectors.toList());
            attachmentRepository.findByMessageIdInOrderByIdAsc(messageIds).stream()
                    .filter(attachment -> userId.equals(attachment.getUserId()))
                    .filter(attachment -> attachment.getMessageId() != null)
                    .forEach(attachment -> attachmentsByMessage.computeIfAbsent(attachment.getMessageId(),
                            key -> new ArrayList<>()).add(new MessageAttachment(attachment.getId(), attachment.getName(),
                            attachment.getContentType(), attachment.getSizeBytes())));
        }
        return PageResp.of(result.getNumber() + 1, result.getSize(), result.getTotalElements(),
                messages.stream()
                        .map(message -> toResponse(message, attachmentsByMessage.getOrDefault(message.getId(), List.of())))
                        .collect(Collectors.toList()));
    }

    private List<ConversationTurn> conversationHistory(ConversationEntity conversation, AgentModeEnum mode) {
        List<ConversationTurn> history = new ArrayList<>();
        history.add(systemMessage(conversation, mode));
        GetMockPlanResp latestPlan = mockPlanService.findLatest(conversation.getId());
        if (latestPlan != null && latestPlan.getValidation() != null
                && "FAILED".equals(latestPlan.getValidation().getStatus())) {
            history.add(planValidationMessage(latestPlan));
        }
        List<ConversationMessageEntity> messages = messageRepository.findByConversationIdOrderByIdAsc(conversation.getId());
        compactContext(conversation, messages);
        if (StringUtils.isNotBlank(conversation.getContextSummary())) {
            ConversationTurn summary = new ConversationTurn();
            summary.setRole(MessageRoleEnum.SYSTEM.wireValue());
            summary.setContent(conversation.getContextSummary());
            history.add(summary);
        }
        appendMessageHistory(history, conversation, messages);
        return history;
    }

    private ConversationTurn systemMessage(ConversationEntity conversation, AgentModeEnum mode) {
        ConversationTurn systemMsg = new ConversationTurn();
        systemMsg.setRole(MessageRoleEnum.SYSTEM.wireValue());
        systemMsg.setContent(promptTemplateRegistry.get(PromptTemplateRegistry.AGENT_SYSTEM) + "\n\n"
                + promptTemplateRegistry.get(PromptTemplateRegistry.AGENT_MODE_PREFIX + mode.name().toLowerCase()) + "\n\n"
                + scopePrompt(conversation) + "\n\n"
                + promptTemplateRegistry.get(PromptTemplateRegistry.AGENT_PROTOCOL_PREFIX + protocolSlug(conversation)));
        return systemMsg;
    }

    private String scopePrompt(ConversationEntity conversation) {
        if (conversation.getEndpointId() == null) {
            return promptTemplateRegistry.render(PromptTemplateRegistry.AGENT_ENDPOINT_SCOPE,
                    new PromptVariable("SERVER_ID", String.valueOf(conversation.getServerId())));
        }
        EndpointEntity endpoint = endpointService.getOrThrow(conversation.getEndpointId());
        return promptTemplateRegistry.render(PromptTemplateRegistry.AGENT_SCENE_SCOPE,
                new PromptVariable("SERVER_ID", String.valueOf(conversation.getServerId())),
                new PromptVariable("ENDPOINT_ID", String.valueOf(endpoint.getId())),
                new PromptVariable("ENDPOINT_ROUTE", JsonUtils.write(endpoint.getRoute())));
    }

    private ConversationTurn planValidationMessage(GetMockPlanResp latestPlan) {
        ConversationTurn validation = new ConversationTurn();
        validation.setRole(MessageRoleEnum.SYSTEM.wireValue());
        validation.setContent(promptTemplateRegistry.render(PromptTemplateRegistry.AGENT_PLAN_VALIDATION,
                new PromptVariable("VALIDATION", JsonUtils.write(latestPlan.getValidation()))));
        return validation;
    }

    private void appendMessageHistory(List<ConversationTurn> history, ConversationEntity conversation,
                                      List<ConversationMessageEntity> messages) {
        Map<Long, List<AttachmentEntity>> attachmentsByMessage = attachmentsByMessageId(messages);
        Map<Long, List<AgentRunOperationEntity>> operationsByRun = operationsByRunId(messages);
        int characterBudget = (int) Math.floor(llmProperties.getModel().getContext() * 3L * 0.8d);
        int remainingCharacters = Math.max(0, characterBudget - history.stream()
                .mapToInt(this::conservativeCharacterCount).sum());
        int start = firstMessageAfterSummary(messages, conversation.getContextSummaryThroughMessageId());
        for (int index = messages.size() - 1; index >= start; index--) {
            ConversationMessageEntity message = messages.get(index);
            ConversationTurn item = toHistoryMessage(message, attachmentsByMessage);
            int itemCharacters = conservativeCharacterCount(item);
            if (itemCharacters <= remainingCharacters) {
                history.add(1, item);
                remainingCharacters -= itemCharacters;
                addRunOperationsToHistory(history, message, operationsByRun);
            }
        }
    }

    private ConversationTurn toHistoryMessage(ConversationMessageEntity message,
                                         Map<Long, List<AttachmentEntity>> attachmentsByMessage) {
        ConversationTurn item = new ConversationTurn();
        item.setRole(message.getRole().wireValue());
        item.setContent(message.getRole() == MessageRoleEnum.USER
                ? userContent(message, attachmentsByMessage.getOrDefault(message.getId(), List.of()))
                : message.getContent());
        return item;
    }

    private Map<Long, List<AttachmentEntity>> attachmentsByMessageId(List<ConversationMessageEntity> messages) {
        List<Long> messageIds = messages.stream().map(ConversationMessageEntity::getId).collect(Collectors.toList());
        if (messageIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return attachmentRepository.findByMessageIdInOrderByIdAsc(messageIds).stream()
                .collect(Collectors.groupingBy(AttachmentEntity::getMessageId));
    }

    private Map<Long, List<AgentRunOperationEntity>> operationsByRunId(List<ConversationMessageEntity> messages) {
        List<Long> runIds = messages.stream().map(ConversationMessageEntity::getAgentRunId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        if (runIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return agentRunOperationRepository.findByAgentRunIdInOrderBySequenceAsc(runIds).stream()
                .collect(Collectors.groupingBy(AgentRunOperationEntity::getAgentRunId));
    }

    private void addRunOperationsToHistory(List<ConversationTurn> history, ConversationMessageEntity message,
                                           Map<Long, List<AgentRunOperationEntity>> operationsByRun) {
        if (message.getRole() != MessageRoleEnum.ASSISTANT || message.getAgentRunId() == null) {
            return;
        }
        List<AgentRunOperationEntity> operations = operationsByRun.getOrDefault(message.getAgentRunId(), List.of());
        if (operations.isEmpty()) {
            return;
        }
        ConversationTurn toolCalls = new ConversationTurn();
        toolCalls.setRole(MessageRoleEnum.ASSISTANT.wireValue());
        toolCalls.setToolCalls(operations.stream().map(operation -> new TurnToolCall(operation.getToolCallId(),
                operation.getTool(), operation.getArguments())).collect(Collectors.toList()));
        List<ConversationTurn> restored = new ArrayList<>();
        restored.add(toolCalls);
        for (AgentRunOperationEntity operation : operations) {
            ConversationTurn toolResult = new ConversationTurn();
            toolResult.setRole(MessageRoleEnum.TOOL.wireValue());
            toolResult.setToolCallId(operation.getToolCallId());
            toolResult.setContent(operation.getResult());
            restored.add(toolResult);
        }
        history.addAll(1, restored);
    }

    private void compactContext(ConversationEntity conversation, List<ConversationMessageEntity> messages) {
        int recentMessages = Math.min(llmProperties.getContextSummaryRecentMessages(), messages.size());
        if (messages.size() <= llmProperties.getContextSummaryMessageLimit() || recentMessages >= messages.size()) {
            return;
        }
        int summaryEnd = messages.size() - recentMessages;
        ConversationMessageEntity lastIncluded = messages.get(summaryEnd - 1);
        Long summarizedThrough = conversation.getContextSummaryThroughMessageId();
        if (summarizedThrough != null && summarizedThrough >= lastIncluded.getId()) {
            return;
        }
        Map<Long, List<AgentRunOperationEntity>> operationsByRun = operationsByRunId(messages.subList(0, summaryEnd));
        String source = summarizeSource(conversation.getContextSummary(), messages, summaryEnd, summarizedThrough, operationsByRun);
        if (source.isEmpty()) {
            return;
        }
        ConversationTurn system = new ConversationTurn();
        system.setRole(MessageRoleEnum.SYSTEM.wireValue());
        system.setContent(promptTemplateRegistry.get(PromptTemplateRegistry.AGENT_CONTEXT_SUMMARY_SYSTEM));
        ConversationTurn content = new ConversationTurn();
        content.setRole(MessageRoleEnum.USER.wireValue());
        content.setContent(source);
        List<ConversationTurn> summaryHistory = new ArrayList<>();
        summaryHistory.add(system);
        summaryHistory.add(content);
        conversation.setContextSummary(client.chat(summaryHistory));
        conversation.setContextSummaryThroughMessageId(lastIncluded.getId());
        conversationRepository.save(conversation);
    }

    private String summarizeSource(String previousSummary, List<ConversationMessageEntity> messages, int summaryEnd,
                                   Long summarizedThrough, Map<Long, List<AgentRunOperationEntity>> operationsByRun) {
        StringBuilder source = new StringBuilder();
        if (StringUtils.isNotBlank(previousSummary)) {
            source.append(previousSummary).append("\n\n");
        }
        for (int index = 0; index < summaryEnd; index++) {
            ConversationMessageEntity message = messages.get(index);
            if (summarizedThrough != null && message.getId() <= summarizedThrough) {
                continue;
            }
            source.append(message.getRole().wireValue()).append(": ").append(message.getContent());
            if (message.getAgentRunId() != null) {
                source.append("\nTool results: ").append(JsonUtils.write(
                        operationsByRun.getOrDefault(message.getAgentRunId(), List.of())));
            }
            source.append("\n\n");
        }
        return source.toString();
    }

    private int firstMessageAfterSummary(List<ConversationMessageEntity> messages, Long summarizedThrough) {
        if (summarizedThrough == null) {
            return Math.max(0, messages.size() - llmProperties.getContextSummaryMessageLimit());
        }
        for (int index = 0; index < messages.size(); index++) {
            if (messages.get(index).getId() > summarizedThrough) {
                return index;
            }
        }
        return messages.size();
    }

    private int conservativeCharacterCount(Object value) {
        return JsonUtils.write(value).length();
    }

    private Object userContent(ConversationMessageEntity message, List<AttachmentEntity> messageAttachments) {
        Long userId = SecurityUtils.currentUserId();
        List<AttachmentEntity> attachments = messageAttachments.stream()
                .filter(attachment -> userId.equals(attachment.getUserId()))
                .filter(attachment -> attachment.getParseStatus() == AttachmentParseStatusEnum.READY)
                .collect(Collectors.toList());
        if (attachments.isEmpty()) {
            return message.getContent();
        }
        List<TurnPart> parts = new ArrayList<>();
        if (StringUtils.isNotBlank(message.getContent())) {
            parts.add(textPart(message.getContent()));
        }
        for (AttachmentEntity attachment : attachments) {
            parts.add(attachmentPart(attachment));
        }
        return parts;
    }

    private TurnPart attachmentPart(AttachmentEntity attachment) {
        if (!isImage(attachment)) {
            String text = StringUtils.defaultString(attachment.getParsedText());
            if (text.length() > ATTACHMENT_TEXT_LIMIT) {
                log.warn("Attachment text truncated for LLM context: id={}, name={}, original={} chars, limit={} chars",
                        attachment.getId(), attachment.getName(), text.length(), ATTACHMENT_TEXT_LIMIT);
                text = text.substring(0, ATTACHMENT_TEXT_LIMIT)
                        + "\n[Truncated: the document exceeds the context budget. Ask the user for the specific sections you still need.]";
            }
            return TurnPart.text("[Attachment: " + attachment.getName() + "]\n" + text
                    + "\n[End attachment: " + attachment.getName() + "]");
        }
        return imagePart(attachment);
    }

    /** 单附件注入 LLM 的文本上限（2026-12-21）：大规范全文无截断会撑爆消息预算被 appendMessageHistory 静默丢弃，故截断并在文内明示。 */
    private static final int ATTACHMENT_TEXT_LIMIT = 60_000;

    private TurnPart textPart(String text) {
        return TurnPart.text(text);
    }

    private TurnPart imagePart(AttachmentEntity attachment) {
        String contentType = imageContentType(attachment);
        String dataUrl = "data:" + contentType + ";base64,"
                + Base64.getEncoder().encodeToString(attachmentService.readOriginalBytes(attachment));
        return TurnPart.imageUrl(dataUrl);
    }

    private boolean isImage(AttachmentEntity attachment) {
        String contentType = StringUtils.defaultString(attachment.getContentType()).toLowerCase();
        return contentType.startsWith("image/") || attachment.getName().toLowerCase().matches(".*\\.(png|jpe?g|webp)$");
    }

    private String imageContentType(AttachmentEntity attachment) {
        String contentType = StringUtils.defaultString(attachment.getContentType()).toLowerCase();
        if (contentType.startsWith("image/")) {
            return contentType;
        }
        String name = attachment.getName().toLowerCase();
        if (name.endsWith(".png")) {
            return "image/png";
        }
        if (name.endsWith(".webp")) {
            return "image/webp";
        }
        return "image/jpeg";
    }

    private String protocolSlug(ConversationEntity conversation) {
        return serverService.getOrThrow(conversation.getServerId()).getProtocol().name().toLowerCase();
    }

    private ConversationEntity conversationForCurrentUser(Long id) {
        ConversationEntity entity = Asserts.notNull(conversationRepository.findById(id).orElse(null),
                ConversationErrorCodeEnum.CONVERSATION_NOT_FOUND);
        ensureCurrentUser(entity.getUserId());
        serverService.getOrThrow(entity.getServerId());
        return entity;
    }

    private ConversationEntity activeConversationForCurrentUser(Long id) {
        ConversationEntity conversation = conversationForCurrentUser(id);
        Asserts.isTrue(conversation.getStatus() != ConversationStatusEnum.ARCHIVED,
                ConversationErrorCodeEnum.CONVERSATION_ARCHIVED);
        return conversation;
    }

    private void ensureCurrentUser(Long userId) {
        Asserts.isTrue(SecurityUtils.currentUserId().equals(userId), ConversationErrorCodeEnum.CONVERSATION_FORBIDDEN);
    }

    private ConversationMessageEntity saveMessage(ConversationEntity conversation, MessageRoleEnum role, String content) {
        return saveMessage(conversation, null, role, content);
    }

    private ConversationMessageEntity saveMessage(ConversationEntity conversation, Long agentRunId, MessageRoleEnum role, String content) {
        ConversationMessageEntity m = new ConversationMessageEntity();
        m.setConversationId(conversation.getId());
        m.setUserId(conversation.getUserId());
        m.setServerId(conversation.getServerId());
        m.setAgentRunId(agentRunId);
        m.setRole(role);
        m.setContent(content);
        return messageRepository.save(m);
    }

    private AgentRunEntity createRun(ConversationEntity conversation, AgentModeEnum mode, Long mockPlanId) {
        return agentRunService.create(conversation, mode, mockPlanId);
    }

    private PageConversationItem toResponse(ConversationEntity e) {
        return new PageConversationItem(e.getId(), e.getServerId(), e.getEndpointId(), e.getTitle(), e.getStatus());
    }

    private GetAgentRunResp toResponse(AgentRunEntity run) {
        return new GetAgentRunResp(run.getId(), run.getStatus().name(), run.getMode().name(), run.getMockPlanId(),
                run.getCompletedOperations(), run.getSummary(), run.getErrorCode(), run.getErrorMessage(), run.getCreatedAt(), run.getUpdatedAt(),
                agentRunOperationRepository.findByAgentRunIdOrderBySequenceAsc(run.getId()).stream()
                        .map(this::toResponse)
                        .collect(Collectors.toList()));
    }

    private AgentRunOperationEntity startOperation(AgentRunEntity run, int sequence, String tool, String toolCallId, String arguments) {
        AgentRunOperationEntity operation = new AgentRunOperationEntity();
        operation.setAgentRunId(run.getId());
        operation.setSequence(sequence);
        operation.setTool(tool);
        operation.setToolCallId(toolCallId);
        operation.setArguments(arguments);
        operation.setStatus(AgentRunOperationStatusEnum.RUNNING);
        operation.setResult("");
        operation.setStartedAt(Instant.now());
        AgentRunOperationEntity saved = agentRunOperationRepository.save(operation);
        return saved == null ? operation : saved;
    }

    private void completeOperation(AgentRunOperationEntity operation, AgentRunOperationStatusEnum status, String result) {
        operation.setStatus(status);
        operation.setResult(result);
        operation.setCompletedAt(Instant.now());
        if (status == AgentRunOperationStatusEnum.FAILED) {
            operation.setErrorCode("TOOL_EXECUTION_FAILED");
            operation.setErrorMessage(result);
        }
        agentRunOperationRepository.save(operation);
    }

    private boolean isToolFailure(String result) {
        try {
            ToolExecutionResult toolResult = JsonUtils.read(result, ToolExecutionResult.class);
            return toolResult == null || !toolResult.isSuccess();
        } catch (Exception e) {
            return true;
        }
    }

    private GetMockPlanResp submitMockPlan(ConversationEntity conversation, String arguments) {
        Map<String, Object> values = StringUtils.isBlank(arguments) ? Collections.<String, Object>emptyMap()
                : JsonUtils.readMap(arguments);
        MockPlan plan;
        try {
            plan = JsonUtils.convertValue(values.get("plan"), MockPlan.class);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw Asserts.fail(MockPlanErrorCodeEnum.MOCK_PLAN_ARGUMENTS_INVALID);
        }
        return mockPlanService.createDraft(conversation, Asserts.notNull(plan,
                MockPlanErrorCodeEnum.MOCK_PLAN_ARGUMENTS_INVALID));
    }

    private AgentRunOperation toResponse(AgentRunOperationEntity operation) {
        return new AgentRunOperation(operation.getId(), operation.getSequence(), operation.getTool(), operation.getToolCallId(),
                operation.getArguments(), operation.getStatus().name(), operation.getResult(), operation.getStartedAt(),
                operation.getCompletedAt(), operation.getErrorCode(), operation.getErrorMessage());
    }

    private List<MessageAttachment> attachmentsOf(ConversationMessageEntity e) {
        return attachmentRepository.findByMessageIdOrderByIdAsc(e.getId()).stream()
                .filter(attachment -> SecurityUtils.currentUserId().equals(attachment.getUserId()))
                .map(attachment -> new MessageAttachment(attachment.getId(), attachment.getName(),
                        attachment.getContentType(), attachment.getSizeBytes()))
                .collect(Collectors.toList());
    }

    private PageMessageItem toResponse(ConversationMessageEntity e) {
        return toResponse(e, attachmentsOf(e));
    }

    private PageMessageItem toResponse(ConversationMessageEntity e, List<MessageAttachment> attachments) {
        return new PageMessageItem(e.getId(), e.getAgentRunId(), e.getRole().wireValue(), e.getContent(), attachments);
    }

}
