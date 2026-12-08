package io.mockx.service.service;

import io.mockx.service.response.llm.RestoreConversationResponse;
import io.mockx.service.response.llm.RenameConversationResponse;
import io.mockx.service.response.llm.ListUserConversationResponse;
import io.mockx.service.response.llm.ListMessageResponse;
import io.mockx.service.response.llm.ListConversationResponse;
import io.mockx.service.response.llm.GetUserConversationResponse;
import io.mockx.service.response.llm.ExecuteMockPlanResponse;
import io.mockx.service.response.llm.CreateConversationResponse;
import io.mockx.service.response.llm.ContinueChatResponse;
import io.mockx.service.response.llm.ChatResponse;
import io.mockx.service.response.llm.ArchiveConversationResponse;
import org.springframework.util.CollectionUtils;
import io.mockx.common.web.Page;
import io.mockx.service.integration.llm.AgentResult;
import io.mockx.service.response.llm.GetAgentRunResponse;
import io.mockx.service.response.llm.MockPlan;
import io.mockx.service.response.llm.GetMockPlanResponse;
import io.mockx.service.response.llm.AgentRunOperation;
import io.mockx.service.integration.llm.ChatCompletionMessage;
import io.mockx.service.integration.llm.ChatCompletionResponse;
import io.mockx.service.integration.llm.ChatContentPart;
import io.mockx.service.integration.llm.ChatMessage;
import io.mockx.service.integration.llm.OpenAiToolDefinition;
import io.mockx.service.integration.llm.ChatToolCall;
import io.mockx.service.integration.llm.ChatToolCallFunction;
import io.mockx.service.request.llm.ChatRequest;
import io.mockx.service.response.llm.ListConversationResponseItem;
import io.mockx.service.request.llm.CreateConversationRequest;
import io.mockx.service.response.llm.ListMessageResponseItem;
import io.mockx.service.response.llm.MessageAttachment;
import io.mockx.service.response.llm.ToolCallResponse;
import io.mockx.service.response.llm.ToolResultResponse;
import io.mockx.service.integration.llm.ToolExecutionResult;
import io.mockx.service.request.llm.UpdateConversationRequest;
import io.mockx.service.response.llm.ListUserConversationResponseItem;
import io.mockx.service.config.LlmProperties;
import io.mockx.service.entity.ConversationEntity;
import io.mockx.service.entity.AgentRunEntity;
import io.mockx.service.entity.AgentRunOperationEntity;
import io.mockx.service.entity.ConversationMessageEntity;
import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.enums.AttachmentParseStatusEnum;
import io.mockx.service.enums.AgentRunStatusEnum;
import io.mockx.service.enums.AgentModeEnum;
import io.mockx.service.enums.MessageRoleEnum;
import io.mockx.service.enums.AgentRunOperationStatusEnum;
import io.mockx.service.enums.ConversationStatusEnum;
import io.mockx.common.error.ServiceException;
import io.mockx.common.error.Asserts;
import io.mockx.common.error.CommonErrorCodeEnum;
import io.mockx.service.repository.ConversationMessageRepository;
import io.mockx.service.repository.AgentRunRepository;
import io.mockx.service.repository.AgentRunOperationRepository;
import io.mockx.service.repository.ConversationRepository;
import io.mockx.service.repository.AttachmentRepository;
import io.mockx.service.repository.EndpointRepository;
import io.mockx.service.security.SecurityUtils;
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
import java.util.Map;
import java.util.Objects;
import java.util.Base64;
import java.util.stream.Collectors;

import java.util.Set;
import io.mockx.service.exception.AdminErrorCodeEnum;
import io.mockx.service.exception.AgentErrorCodeEnum;
import io.mockx.service.exception.ConversationErrorCodeEnum;
import io.mockx.service.exception.EndpointErrorCodeEnum;
import io.mockx.service.exception.LlmErrorCodeEnum;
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
    public CreateConversationResponse createConversation(Long serverId, Long endpointId, CreateConversationRequest request) {
        Asserts.isTrue(!SecurityUtils.isAdmin(), AdminErrorCodeEnum.ADMIN_CANNOT_CREATE_CONVERSATION);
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
        return new CreateConversationResponse(saved.getId(), saved.getServerId(), saved.getEndpointId(), saved.getTitle(), saved.getStatus());
    }

    private static final int LIST_LIMIT = 200;

    private static final int MAX_AGENT_TOOL_ROUNDS = 24;

    @Transactional(readOnly = true)
    public ListConversationResponse listConversations(Long serverId) {
        serverService.getOrThrow(serverId);
        Long userId = SecurityUtils.currentUserId();
        return new ListConversationResponse(conversationRepository
                .findByServerIdAndUserId(serverId, userId, PageRequest.of(0, LIST_LIMIT))
                .getContent().stream().map(this::toResponse).collect(Collectors.toList()));
    }

    @Transactional(readOnly = true)
    public Page<ListConversationResponseItem> pageConversations(Long serverId, long page, long size) {
        serverService.getOrThrow(serverId);
        Pageable pageable = PageUtils.of(page, size, Sort.by(Sort.Direction.DESC, "id"));
        var result = conversationRepository
                .findByServerIdAndUserId(serverId, SecurityUtils.currentUserId(), pageable);
        return new Page<>(result.getContent().stream().map(this::toResponse).collect(Collectors.toList()), result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public ListUserConversationResponse listUserConversations() {
        List<ConversationEntity> conversations = conversationRepository
                .findByUserId(SecurityUtils.currentUserId(), PageRequest.of(0, LIST_LIMIT))
                .getContent();
        List<Long> endpointIds = conversations.stream().map(ConversationEntity::getEndpointId).filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, String> endpointNames = endpointIds.isEmpty() ? Collections.<Long, String>emptyMap()
                : endpointRepository.findAllById(endpointIds).stream().collect(Collectors.toMap(EndpointEntity::getId, EndpointEntity::getName));
        Map<Long, String> serverNames = serverService.resolveNamesByIds(conversations.stream()
                .map(ConversationEntity::getServerId).filter(Objects::nonNull).collect(Collectors.toSet()));
        return new ListUserConversationResponse(conversations.stream()
                .map(conversation -> userConversationView(conversation, endpointNames, serverNames))
                .filter(Objects::nonNull)
                .map(this::toItem)
                .collect(Collectors.toList()));
    }

    @Transactional(readOnly = true)
    public GetUserConversationResponse getUserConversation(Long conversationId) {
        UserConversationView view = currentUserConversationView(conversationId);
        return new GetUserConversationResponse(view.id(), view.serverId(), view.serverName(), view.endpointId(), view.endpointName(), view.title(), view.status(), view.createdAt(), view.updatedAt());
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
    public Page<ListUserConversationResponseItem> pageUserConversations(long page, long size, String keyword,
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
        List<ListUserConversationResponseItem> views = result.getContent().stream()
                .map(conversation -> userConversationView(conversation, endpointNames, serverNames))
                .filter(Objects::nonNull).map(this::toItem).collect(Collectors.toList());
        return new Page<>(views, result.getTotalElements());
    }

    @Transactional
    public RenameConversationResponse rename(Long conversationId, UpdateConversationRequest request) {
        ConversationEntity conversation = conversationForCurrentUser(conversationId);
        conversation.setTitle(request.getTitle().trim());
        conversationRepository.save(conversation);
        UserConversationView view = currentUserConversationView(conversationId);
        return new RenameConversationResponse(view.id(), view.serverId(), view.serverName(), view.endpointId(), view.endpointName(), view.title(), view.status(), view.createdAt(), view.updatedAt());
    }

    @Transactional
    public ArchiveConversationResponse archive(Long conversationId) {
        UserConversationView view = updateStatus(conversationId, ConversationStatusEnum.ARCHIVED);
        return new ArchiveConversationResponse(view.id(), view.serverId(), view.serverName(), view.endpointId(), view.endpointName(), view.title(), view.status(), view.createdAt(), view.updatedAt());
    }

    @Transactional
    public RestoreConversationResponse restore(Long conversationId) {
        UserConversationView view = updateStatus(conversationId, ConversationStatusEnum.ACTIVE);
        return new RestoreConversationResponse(view.id(), view.serverId(), view.serverName(), view.endpointId(), view.endpointName(), view.title(), view.status(), view.createdAt(), view.updatedAt());
    }

    @Transactional
    public void delete(Long conversationId) {
        deleteCascade(conversationForCurrentUser(conversationId));
    }

    /** 服务器删除的会话域级联入口：归属由调用方校验，此处不再逐会话做用户守卫 */
    @Transactional
    public void deleteByServer(Long serverId) {
        for (ConversationEntity conversation : conversationRepository.findByServerId(serverId)) {
            deleteCascade(conversation);
        }
    }

    /** 删除会话及其从属数据：附件（含 S3 afterCommit）、消息、Mock 计划、Agent 运行与操作 */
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

    /** 用户会话视图（带解析名）：列表行元素与详情/写操作载体的共享中性投影（一类多用→中性名） */
    private record UserConversationView(Long id, Long serverId, String serverName, Long endpointId,
                                        String endpointName, String title, ConversationStatusEnum status,
                                        Instant createdAt, Instant updatedAt) {
    }

    private ListUserConversationResponseItem toItem(UserConversationView view) {
        return new ListUserConversationResponseItem(view.id(), view.serverId(), view.serverName(), view.endpointId(),
                view.endpointName(), view.title(), view.status(), view.createdAt(), view.updatedAt());
    }

    public ChatResponse chat(Long conversationId, ChatRequest request) {
        ConversationEntity conversation = activeConversationForCurrentUser(conversationId);
        saveMessage(conversation, MessageRoleEnum.USER, request.getContent());
        ConversationMessageEntity message = completeChat(conversation, request.getMode());
        return new ChatResponse(message.getId(), message.getAgentRunId(), message.getRole().wireValue(), message.getContent(), attachmentsOf(message));
    }

    public ChatResponse chatWithAttachments(Long conversationId, String content, List<MultipartFile> files, AgentModeEnum mode) {
        return chatWithAttachments(new ChatWithAttachmentsRequest(conversationId, content, files, mode));
    }

    public ChatResponse chatWithAttachments(ChatWithAttachmentsRequest request) {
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
        return new ChatResponse(assistant.getId(), assistant.getAgentRunId(), assistant.getRole().wireValue(), assistant.getContent(), attachmentsOf(assistant));
    }

    public ContinueChatResponse continueChat(Long conversationId) {
        ConversationMessageEntity message = completeChat(activeConversationForCurrentUser(conversationId),
                promptTemplateRegistry.get(PromptTemplateRegistry.AGENT_CONTINUE_INSTRUCTION));
        return new ContinueChatResponse(message.getId(), message.getAgentRunId(), message.getRole().wireValue(), message.getContent(), attachmentsOf(message));
    }

    @Transactional(readOnly = true)
    public GetAgentRunResponse findLatestAgentRun(Long conversationId) {
        conversationForCurrentUser(conversationId);
        return agentRunRepository.findFirstByConversationIdOrderByIdDesc(conversationId)
                .map(this::toResponse).orElse(null);
    }

    @Transactional(readOnly = true)
    public GetMockPlanResponse findLatestMockPlan(Long conversationId) {
        conversationForCurrentUser(conversationId);
        return mockPlanService.findLatest(conversationId);
    }

    public GetMockPlanResponse validateMockPlan(Long conversationId, Long planId) {
        return mockPlanService.validate(activeConversationForCurrentUser(conversationId), planId);
    }

    public ExecuteMockPlanResponse executeMockPlan(Long conversationId, Long planId) {
        ConversationEntity conversation = activeConversationForCurrentUser(conversationId);
        GetMockPlanResponse plan = mockPlanService.getOwned(conversation, planId);
        String instruction = promptTemplateRegistry.render(PromptTemplateRegistry.AGENT_APPROVED_PLAN,
                new PromptVariable("PLAN", JsonUtils.write(plan.getPlan())));
        ConversationMessageEntity assistant = completeChat(conversation, AgentModeEnum.BUILD, instruction, plan.getId());
        return new ExecuteMockPlanResponse(assistant.getId(), assistant.getAgentRunId(), assistant.getRole().wireValue(), assistant.getContent(), attachmentsOf(assistant));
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
            List<ChatMessage> history = conversationHistory(conversation, run.getMode());
            if (StringUtils.isNotBlank(continuationInstruction)) {
                ChatMessage instruction = new ChatMessage();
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
        run.setCompletedOperations(run.getCompletedOperations() + result.getToolCalls().size());
        run.setSummary(result.getReply());
        if (!result.isCancelled()) {
            run.setStatus(AgentRunStatusEnum.COMPLETED);
        }
        agentRunRepository.save(run);
        return saveMessage(conversation, run.getId(), MessageRoleEnum.ASSISTANT, result.getReply());
    }

    private AgentResult runAgentLoop(ConversationEntity conversation, List<ChatMessage> history, AgentRunEntity run) {
        List<OpenAiToolDefinition> tools = agentTools.toolDefinitions(run.getMode(), conversation.getEndpointId() != null);
        AgentResult result = new AgentResult();
        for (int round = 0; round < MAX_AGENT_TOOL_ROUNDS; round++) {
            if (isRunCancelled(run)) {
                result.setCancelled(true);
                return result;
            }
            ChatCompletionMessage llmMessage = nextAssistantMessage(history, tools);
            String content = llmMessage.getContent() == null ? "" : llmMessage.getContent();
            List<ChatToolCall> toolCalls = llmMessage.getToolCalls();
            if (toolCalls == null || toolCalls.isEmpty()) {
                result.setReply(content);
                return result;
            }
            history.add(assistantMessage(content, toolCalls));
            if (!executeToolCalls(conversation, history, run, result, toolCalls)) {
                result.setCancelled(true);
                return result;
            }
        }
        throw new ServiceException(AgentErrorCodeEnum.AGENT_LOOP_LIMIT_EXCEEDED);
    }

    private ChatCompletionMessage nextAssistantMessage(List<ChatMessage> history, List<OpenAiToolDefinition> tools) {
        ChatCompletionResponse response = client.chatWithTools(history, tools);
        Asserts.isTrue(response != null && !CollectionUtils.isEmpty(response.getChoices()),
                LlmErrorCodeEnum.LLM_INVALID_RESPONSE);
        return response.getChoices().get(0).getMessage();
    }

    private ChatMessage assistantMessage(String content, List<ChatToolCall> toolCalls) {
        ChatMessage assistantMsg = new ChatMessage();
        assistantMsg.setRole(MessageRoleEnum.ASSISTANT.wireValue());
        assistantMsg.setContent(content.isEmpty() ? null : content);
        assistantMsg.setToolCalls(toolCalls);
        return assistantMsg;
    }

    private boolean executeToolCalls(ConversationEntity conversation, List<ChatMessage> history, AgentRunEntity run,
                                     AgentResult result, List<ChatToolCall> toolCalls) {
        for (ChatToolCall toolCall : toolCalls) {
            if (isRunCancelled(run)) {
                return false;
            }
            ToolOutcome outcome = executeToolCall(conversation, run, result, toolCall);
            completeOperation(outcome.operation(), outcome.status(), outcome.result());
            result.getToolCalls().add(new ToolCallResponse(toolCall.getId(), outcome.toolName(),
                    toolCall.getFunction().getArguments()));
            result.getToolResults().add(new ToolResultResponse(toolCall.getId(), outcome.toolName(), outcome.result()));
            addToolResult(history, toolCall.getId(), outcome.result());
        }
        return true;
    }

    private ToolOutcome executeToolCall(ConversationEntity conversation, AgentRunEntity run, AgentResult result,
                                        ChatToolCall toolCall) {
        String toolCallId = toolCall.getId();
        String fnName = toolCall.getFunction().getName();
        String fnArgs = toolCall.getFunction().getArguments();
        AgentRunOperationEntity operation = startOperation(run, result.getToolCalls().size() + 1, fnName, toolCallId, fnArgs);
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
            GetMockPlanResponse plan = submitMockPlan(conversation, fnArgs);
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

    private void addToolResult(List<ChatMessage> history, String toolCallId, String toolResult) {
        ChatMessage toolResultMsg = new ChatMessage();
        toolResultMsg.setRole(MessageRoleEnum.TOOL.wireValue());
        toolResultMsg.setToolCallId(toolCallId);
        toolResultMsg.setContent(toolResult);
        history.add(toolResultMsg);
    }

    @Transactional(readOnly = true)
    public ListMessageResponse listMessages(Long conversationId) {
        conversationForCurrentUser(conversationId);
        List<ConversationMessageEntity> messages = messageRepository.findTop200ByConversationIdOrderByIdAsc(conversationId);
        Long userId = SecurityUtils.currentUserId();
        Map<Long, List<MessageAttachment>> attachmentsByMessage = attachmentRepository.findTop200ByConversationId(conversationId).stream()
                .filter(attachment -> userId.equals(attachment.getUserId()))
                .filter(attachment -> attachment.getMessageId() != null)
                .collect(Collectors.groupingBy(AttachmentEntity::getMessageId,
                        Collectors.mapping(attachment -> new MessageAttachment(attachment.getId(), attachment.getName(),
                                attachment.getContentType(), attachment.getSizeBytes()), Collectors.toList())));
        return new ListMessageResponse(messages.stream()
                .map(message -> toResponse(message, attachmentsByMessage.getOrDefault(message.getId(), List.of())))
                .collect(Collectors.toList()));
    }

    private List<ChatMessage> conversationHistory(ConversationEntity conversation, AgentModeEnum mode) {
        List<ChatMessage> history = new ArrayList<>();
        history.add(systemMessage(conversation, mode));
        GetMockPlanResponse latestPlan = mockPlanService.findLatest(conversation.getId());
        if (latestPlan != null && latestPlan.getValidation() != null
                && "FAILED".equals(latestPlan.getValidation().getStatus())) {
            history.add(planValidationMessage(latestPlan));
        }
        List<ConversationMessageEntity> messages = messageRepository.findByConversationIdOrderByIdAsc(conversation.getId());
        compactContext(conversation, messages);
        if (StringUtils.isNotBlank(conversation.getContextSummary())) {
            ChatMessage summary = new ChatMessage();
            summary.setRole(MessageRoleEnum.SYSTEM.wireValue());
            summary.setContent(conversation.getContextSummary());
            history.add(summary);
        }
        appendMessageHistory(history, conversation, messages);
        return history;
    }

    private ChatMessage systemMessage(ConversationEntity conversation, AgentModeEnum mode) {
        ChatMessage systemMsg = new ChatMessage();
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

    private ChatMessage planValidationMessage(GetMockPlanResponse latestPlan) {
        ChatMessage validation = new ChatMessage();
        validation.setRole(MessageRoleEnum.SYSTEM.wireValue());
        validation.setContent(promptTemplateRegistry.render(PromptTemplateRegistry.AGENT_PLAN_VALIDATION,
                new PromptVariable("VALIDATION", JsonUtils.write(latestPlan.getValidation()))));
        return validation;
    }

    private void appendMessageHistory(List<ChatMessage> history, ConversationEntity conversation,
                                      List<ConversationMessageEntity> messages) {
        Map<Long, List<AttachmentEntity>> attachmentsByMessage = attachmentsByMessageId(messages);
        Map<Long, List<AgentRunOperationEntity>> operationsByRun = operationsByRunId(messages);
        int characterBudget = (int) Math.floor(llmProperties.getModel().getContext() * 3L * 0.8d);
        int remainingCharacters = Math.max(0, characterBudget - history.stream()
                .mapToInt(this::conservativeCharacterCount).sum());
        int start = firstMessageAfterSummary(messages, conversation.getContextSummaryThroughMessageId());
        for (int index = messages.size() - 1; index >= start; index--) {
            ConversationMessageEntity message = messages.get(index);
            ChatMessage item = toHistoryMessage(message, attachmentsByMessage);
            int itemCharacters = conservativeCharacterCount(item);
            if (itemCharacters <= remainingCharacters) {
                history.add(1, item);
                remainingCharacters -= itemCharacters;
                addRunOperationsToHistory(history, message, operationsByRun);
            }
        }
    }

    private ChatMessage toHistoryMessage(ConversationMessageEntity message,
                                         Map<Long, List<AttachmentEntity>> attachmentsByMessage) {
        ChatMessage item = new ChatMessage();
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

    private void addRunOperationsToHistory(List<ChatMessage> history, ConversationMessageEntity message,
                                           Map<Long, List<AgentRunOperationEntity>> operationsByRun) {
        if (message.getRole() != MessageRoleEnum.ASSISTANT || message.getAgentRunId() == null) {
            return;
        }
        List<AgentRunOperationEntity> operations = operationsByRun.getOrDefault(message.getAgentRunId(), List.of());
        if (operations.isEmpty()) {
            return;
        }
        ChatMessage toolCalls = new ChatMessage();
        toolCalls.setRole(MessageRoleEnum.ASSISTANT.wireValue());
        toolCalls.setToolCalls(operations.stream().map(operation -> new ChatToolCall(operation.getToolCallId(), "function",
                new ChatToolCallFunction(operation.getTool(), operation.getArguments()))).collect(Collectors.toList()));
        List<ChatMessage> restored = new ArrayList<>();
        restored.add(toolCalls);
        for (AgentRunOperationEntity operation : operations) {
            ChatMessage toolResult = new ChatMessage();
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
        ChatMessage system = new ChatMessage();
        system.setRole(MessageRoleEnum.SYSTEM.wireValue());
        system.setContent(promptTemplateRegistry.get(PromptTemplateRegistry.AGENT_CONTEXT_SUMMARY_SYSTEM));
        ChatMessage content = new ChatMessage();
        content.setRole(MessageRoleEnum.USER.wireValue());
        content.setContent(source);
        List<ChatMessage> summaryHistory = new ArrayList<>();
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
        List<ChatContentPart> parts = new ArrayList<>();
        if (StringUtils.isNotBlank(message.getContent())) {
            parts.add(textPart(message.getContent()));
        }
        for (AttachmentEntity attachment : attachments) {
            parts.add(attachmentPart(attachment));
        }
        return parts;
    }

    private ChatContentPart attachmentPart(AttachmentEntity attachment) {
        if (!isImage(attachment)) {
            return textPart("[Attachment: " + attachment.getName() + "]\n"
                    + StringUtils.defaultString(attachment.getParsedText())
                    + "\n[End attachment: " + attachment.getName() + "]");
        }
        return imagePart(attachment);
    }

    private ChatContentPart textPart(String text) {
        return new ChatContentPart("text", text, null);
    }

    private ChatContentPart imagePart(AttachmentEntity attachment) {
        String contentType = imageContentType(attachment);
        String dataUrl = "data:" + contentType + ";base64,"
                + Base64.getEncoder().encodeToString(attachmentService.readOriginalBytes(attachment));
        return new ChatContentPart("image_url", null, dataUrl);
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

    private ListConversationResponseItem toResponse(ConversationEntity e) {
        return new ListConversationResponseItem(e.getId(), e.getServerId(), e.getEndpointId(), e.getTitle(), e.getStatus());
    }

    private GetAgentRunResponse toResponse(AgentRunEntity run) {
        return new GetAgentRunResponse(run.getId(), run.getStatus().name(), run.getMode().name(), run.getMockPlanId(),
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

    private GetMockPlanResponse submitMockPlan(ConversationEntity conversation, String arguments) {
        Map<String, Object> values = StringUtils.isBlank(arguments) ? Collections.<String, Object>emptyMap()
                : JsonUtils.readMap(arguments);
        MockPlan plan;
        try {
            plan = JsonUtils.convertValue(values.get("plan"), MockPlan.class);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new ServiceException(MockPlanErrorCodeEnum.MOCK_PLAN_ARGUMENTS_INVALID);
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

    private ListMessageResponseItem toResponse(ConversationMessageEntity e) {
        return toResponse(e, attachmentsOf(e));
    }

    private ListMessageResponseItem toResponse(ConversationMessageEntity e, List<MessageAttachment> attachments) {
        return new ListMessageResponseItem(e.getId(), e.getAgentRunId(), e.getRole().wireValue(), e.getContent(), attachments);
    }

}
