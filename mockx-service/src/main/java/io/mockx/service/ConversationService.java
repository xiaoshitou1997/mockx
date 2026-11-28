package io.mockx.service;

import org.springframework.util.CollectionUtils;
import io.mockx.common.web.Page;
import io.mockx.dto.llm.AgentResult;
import io.mockx.dto.llm.AgentRunView;
import io.mockx.dto.llm.MockPlan;
import io.mockx.dto.llm.MockPlanView;
import io.mockx.dto.llm.AgentRunOperationView;
import io.mockx.dto.llm.ChatCompletionMessage;
import io.mockx.dto.llm.ChatCompletionResponse;
import io.mockx.dto.llm.ChatContentPart;
import io.mockx.dto.llm.ChatMessage;
import io.mockx.dto.llm.OpenAiToolDefinition;
import io.mockx.dto.llm.ChatToolCall;
import io.mockx.dto.llm.ChatToolCallFunction;
import io.mockx.dto.llm.ChatRequest;
import io.mockx.dto.llm.ConversationView;
import io.mockx.dto.llm.CreateConversationRequest;
import io.mockx.dto.llm.MessageView;
import io.mockx.dto.llm.MessageAttachmentView;
import io.mockx.dto.llm.ToolCallView;
import io.mockx.dto.llm.ToolResultView;
import io.mockx.dto.llm.ToolExecutionResult;
import io.mockx.dto.llm.UpdateConversationRequest;
import io.mockx.dto.llm.UserConversationView;
import io.mockx.config.LlmProperties;
import io.mockx.entity.ConversationEntity;
import io.mockx.entity.AgentRunEntity;
import io.mockx.entity.AgentRunOperationEntity;
import io.mockx.entity.ConversationMessageEntity;
import io.mockx.entity.EndpointEntity;
import io.mockx.enums.AttachmentParseStatus;
import io.mockx.enums.AgentRunStatus;
import io.mockx.enums.AgentMode;
import io.mockx.enums.AgentRunOperationStatus;
import io.mockx.enums.ConversationStatus;
import io.mockx.common.error.ServiceException;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.repository.ConversationMessageRepository;
import io.mockx.repository.AgentRunRepository;
import io.mockx.repository.AgentRunOperationRepository;
import io.mockx.repository.ConversationRepository;
import io.mockx.repository.AttachmentRepository;
import io.mockx.repository.EndpointRepository;
import io.mockx.security.SecurityUtils;
import io.mockx.entity.AttachmentEntity;
import io.mockx.util.JsonUtils;
import io.mockx.util.PageUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Base64;
import java.time.LocalDateTime;
import java.util.stream.Collectors;

@Service
public class ConversationService {
    private final ConversationRepository conversationRepository;
    private final ConversationMessageRepository messageRepository;
    private final AttachmentRepository attachmentRepository;
    private final EndpointRepository endpointRepository;
    private final ServerService serverService;
    private final LlmChatClient client;
    private final EndpointService endpointService;
    private final AttachmentService attachmentService;
    private final LlmProperties llmProperties;
    private final MockxAgentTools agentTools;
    private final AgentRunRepository agentRunRepository;
    private final AgentRunService agentRunService;
    private final AgentRunOperationRepository agentRunOperationRepository;
    private final PromptManager promptManager;
    private final MockPlanService mockPlanService;

    @Autowired
    public ConversationService(ConversationRepository conversationRepository,
                               ConversationMessageRepository messageRepository,
                               AttachmentRepository attachmentRepository,
                               EndpointRepository endpointRepository,
                               ServerService serverService,
                               LlmChatClient client,
                               EndpointService endpointService,
                               AttachmentService attachmentService,
                               LlmProperties llmProperties,
                               MockxAgentTools agentTools,
                               AgentRunRepository agentRunRepository,
                               AgentRunService agentRunService,
                               AgentRunOperationRepository agentRunOperationRepository,
                               PromptManager promptManager,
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
        this.promptManager = promptManager;
        this.mockPlanService = mockPlanService;
    }

    @Transactional(rollbackFor = Exception.class)
    public ConversationView createConversation(Long serverId, Long endpointId, CreateConversationRequest request) {
        // 2026-09-20 裁决：admin 为纯管理角色，不参与业务对话（收回 2026-09"兼具普通用户"裁决）
        if (SecurityUtils.isAdmin())
            throw new ServiceException(MockxErrorCodeEnum.ADMIN_CANNOT_CREATE_CONVERSATION);
        Long resolvedServerId = serverId;
        Long resolvedEndpointId = endpointId != null ? endpointId : request.getEndpointId();
        if (resolvedEndpointId != null) {
            EndpointEntity endpoint = endpointService.getOrThrow(resolvedEndpointId);
            resolvedServerId = endpoint.getServerId();
            if (serverId != null && !serverId.equals(resolvedServerId)) {
                throw new ServiceException(MockxErrorCodeEnum.ENDPOINT_NOT_BELONG_TO_SERVER);
            }
        } else if (resolvedServerId == null) {
            throw new ServiceException(MockxErrorCodeEnum.NEED_SERVER_OR_ENDPOINT);
        } else {
            serverService.getOrThrow(resolvedServerId);
        }
        ConversationEntity entity = new ConversationEntity();
        entity.setUserId(SecurityUtils.currentUserId());
        entity.setServerId(resolvedServerId);
        entity.setEndpointId(resolvedEndpointId);
        entity.setTitle(request.getTitle());
        return toView(conversationRepository.save(entity));
    }

    /** 侧栏会话列表单次返回上限；更大规模走分页接口（pageConversations）。 */
    private static final int LIST_LIMIT = 200;

    public List<ConversationView> listConversations(Long serverId) {
        serverService.getOrThrow(serverId);
        Long userId = SecurityUtils.currentUserId();
        // 用户本人会话 + 数量上限（有界列表），替代旧实现的全量拉取后内存过滤
        return conversationRepository
                .findByServerIdAndUserId(serverId, userId, PageRequest.of(0, LIST_LIMIT))
                .getContent().stream().map(this::toView).collect(Collectors.toList());
    }

    public Page<ConversationView> pageConversations(Long serverId, long page, long size) {
        serverService.getOrThrow(serverId);
        Pageable pageable = PageUtils.of(page, size, Sort.by(Sort.Direction.DESC, "id"));
        var result = conversationRepository
                .findByServerIdAndUserId(serverId, SecurityUtils.currentUserId(), pageable);
        return new Page<>(result.getContent().stream().map(this::toView).collect(Collectors.toList()), result.getTotalElements());
    }

    public List<UserConversationView> listUserConversations() {
        // 有界列表：跨服务器侧栏最多返回最近 LIST_LIMIT 条，更早会话走分页接口
        List<ConversationEntity> conversations = conversationRepository
                .findByUserId(SecurityUtils.currentUserId(), PageRequest.of(0, LIST_LIMIT))
                .getContent();
        List<Long> endpointIds = conversations.stream().map(ConversationEntity::getEndpointId).filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, String> endpointNames = endpointIds.isEmpty() ? Collections.<Long, String>emptyMap()
                : endpointRepository.findAllById(endpointIds).stream().collect(Collectors.toMap(EndpointEntity::getId, EndpointEntity::getName));
        // Batch-load server names once to avoid a per-conversation lookup (rule 22: no N+1).
        Map<Long, String> serverNames = serverService.namesByIds(conversations.stream()
                .map(ConversationEntity::getServerId).filter(Objects::nonNull).collect(Collectors.toSet()));
        return conversations.stream()
                .map(conversation -> userConversationView(conversation, endpointNames, serverNames))
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
    }

    public UserConversationView getUserConversation(Long conversationId) {
        ConversationEntity conversation = conversationForCurrentUser(conversationId);
        Map<Long, String> endpointNames = conversation.getEndpointId() == null ? Collections.<Long, String>emptyMap()
                : endpointRepository.findById(conversation.getEndpointId())
                .map(endpoint -> Collections.singletonMap(endpoint.getId(), endpoint.getName()))
                .orElse(Collections.<Long, String>emptyMap());
        UserConversationView view = userConversationView(conversation, endpointNames,
                conversation.getServerId() == null ? Collections.<Long, String>emptyMap()
                        : serverService.namesByIds(java.util.Set.of(conversation.getServerId())));
        if (view == null) {
            throw new ServiceException(MockxErrorCodeEnum.CONVERSATION_SERVER_NOT_FOUND);
        }
        return view;
    }

    public Page<UserConversationView> pageUserConversations(long page, long size, String keyword,
                                                                   ConversationStatus status) {
        Pageable pageable = PageUtils.of(page, size, Sort.by(Sort.Direction.DESC, "id"));
        var result = conversationRepository
                .searchByUserId(SecurityUtils.currentUserId(), StringUtils.trimToEmpty(keyword), status, pageable);
        List<Long> endpointIds = result.getContent().stream().map(ConversationEntity::getEndpointId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, String> endpointNames = endpointIds.isEmpty() ? Collections.<Long, String>emptyMap()
                : endpointRepository.findAllById(endpointIds).stream()
                .collect(Collectors.toMap(EndpointEntity::getId, EndpointEntity::getName));
        // Batch-load server names once to avoid a per-conversation lookup (rule 22: no N+1).
        Map<Long, String> serverNames = serverService.namesByIds(result.getContent().stream()
                .map(ConversationEntity::getServerId).filter(Objects::nonNull).collect(Collectors.toSet()));
        List<UserConversationView> views = result.getContent().stream()
                .map(conversation -> userConversationView(conversation, endpointNames, serverNames))
                .filter(Objects::nonNull).collect(Collectors.toList());
        return new Page<>(views, result.getTotalElements());
    }

    @Transactional
    public UserConversationView rename(Long conversationId, UpdateConversationRequest request) {
        ConversationEntity conversation = conversationForCurrentUser(conversationId);
        conversation.setTitle(request.getTitle().trim());
        conversationRepository.save(conversation);
        return getUserConversation(conversationId);
    }

    @Transactional
    public UserConversationView archive(Long conversationId) {
        return updateStatus(conversationId, ConversationStatus.ARCHIVED);
    }

    @Transactional
    public UserConversationView restore(Long conversationId) {
        return updateStatus(conversationId, ConversationStatus.ACTIVE);
    }

    @Transactional
    public void delete(Long conversationId) {
        ConversationEntity conversation = conversationForCurrentUser(conversationId);
        attachmentService.deleteConversationAttachments(conversationId);
        messageRepository.deleteByConversationId(conversationId);
        mockPlanService.deleteByConversationId(conversationId);
        List<Long> runIds = agentRunRepository.findByConversationId(conversationId).stream()
                .map(AgentRunEntity::getId)
                .collect(Collectors.toList());
        if (!runIds.isEmpty()) {
            agentRunOperationRepository.deleteByAgentRunIdIn(runIds);
        }
        agentRunRepository.deleteByConversationId(conversationId);
        conversationRepository.delete(conversation);
    }

    private UserConversationView updateStatus(Long conversationId, ConversationStatus status) {
        ConversationEntity conversation = conversationForCurrentUser(conversationId);
        conversation.setStatus(status);
        conversationRepository.save(conversation);
        return getUserConversation(conversationId);
    }

    private UserConversationView userConversationView(ConversationEntity conversation, Map<Long, String> endpointNames,
                                                       Map<Long, String> serverNames) {
        try {
            return new UserConversationView(conversation.getId(), conversation.getServerId(),
                    serverService.getOrThrow(conversation.getServerId()).getName(), conversation.getEndpointId(),
                    conversation.getEndpointId() == null ? null : endpointNames.get(conversation.getEndpointId()),
                    conversation.getTitle(), conversation.getStatus(), conversation.getCreatedAt(), conversation.getUpdatedAt());
        } catch (ServiceException ex) {
            if (ex.getErrorCode() == MockxErrorCodeEnum.SERVER_NOT_FOUND) {
                return null;
            }
            throw ex;
        }
    }

    public MessageView chat(Long conversationId, ChatRequest request) {
        ConversationEntity conversation = activeConversationForCurrentUser(conversationId);
        saveMessage(conversation, "user", request.getContent());
        return completeChat(conversation, request.getMode());
    }

    public MessageView chatWithAttachments(Long conversationId, String content, List<MultipartFile> files, AgentMode mode) {
        if (StringUtils.isBlank(content) && (CollectionUtils.isEmpty(files))) {
            throw new ServiceException(MockxErrorCodeEnum.MESSAGE_OR_ATTACHMENT_REQUIRED);
        }
        ConversationEntity conversation = activeConversationForCurrentUser(conversationId);
        ConversationMessageEntity message = saveMessage(conversation, "user", StringUtils.defaultIfBlank(content, ""));
        if (!CollectionUtils.isEmpty(files)) {
            attachmentService.uploadConversationAttachments(conversation.getServerId(), conversation.getId(), message.getId(), files);
        }
        return completeChat(conversation, mode);
    }

    public MessageView continueChat(Long conversationId) {
        return completeChat(activeConversationForCurrentUser(conversationId), promptManager.get(PromptName.AGENT_CONTINUE_INSTRUCTION));
    }

    public AgentRunView latestAgentRun(Long conversationId) {
        conversationForCurrentUser(conversationId);
        return agentRunRepository.findFirstByConversationIdOrderByIdDesc(conversationId)
                .map(this::toView).orElse(null);
    }

    public MockPlanView latestMockPlan(Long conversationId) {
        conversationForCurrentUser(conversationId);
        return mockPlanService.latest(conversationId);
    }

    public MockPlanView validateMockPlan(Long conversationId, Long planId) {
        return mockPlanService.validate(activeConversationForCurrentUser(conversationId), planId);
    }

    /** 执行计划：以方案为指令启动 BUILD run 直接落地（V2.7 起无 approve 仪式，计划无状态机）。 */
    public MessageView executeMockPlan(Long conversationId, Long planId) {
        ConversationEntity conversation = activeConversationForCurrentUser(conversationId);
        MockPlanView plan = mockPlanService.getOwned(conversation, planId);
        String instruction = promptManager.render(PromptName.AGENT_APPROVED_PLAN,
                new PromptVariable("PLAN", JsonUtils.write(plan.getPlan())));
        return completeChat(conversation, AgentMode.BUILD, instruction, plan.getId());
    }

    @Transactional
    public void cancelAgentRun(Long conversationId, Long runId) {
        activeConversationForCurrentUser(conversationId);
        AgentRunEntity run = agentRunRepository.findByIdAndConversationId(runId, conversationId)
                .orElseThrow(() -> new ServiceException(MockxErrorCodeEnum.AGENT_RUN_NOT_FOUND));
        if (run.getStatus() != AgentRunStatus.RUNNING) {
            throw new ServiceException(MockxErrorCodeEnum.AGENT_RUN_NOT_CANCELLABLE);
        }
        run.setStatus(AgentRunStatus.CANCELLED);
        agentRunRepository.save(run);
    }

    private MessageView completeChat(ConversationEntity conversation, AgentMode mode) {
        return completeChat(conversation, mode, null, null);
    }

    private MessageView completeChat(ConversationEntity conversation, String continuationInstruction) {
        return completeChat(conversation, AgentMode.PLAN, continuationInstruction, null);
    }

    private MessageView completeChat(ConversationEntity conversation, AgentMode mode, String continuationInstruction,
                                     Long mockPlanId) {
        AgentRunEntity run = createRun(conversation, mode == null ? AgentMode.PLAN : mode, mockPlanId);
        AgentResult result;
        try {
            List<ChatMessage> history = conversationHistory(conversation, run.getMode());
            if (StringUtils.isNotBlank(continuationInstruction)) {
                ChatMessage instruction = new ChatMessage();
                instruction.setRole("user");
                instruction.setContent(continuationInstruction);
                history.add(instruction);
            }
            result = runAgentLoop(conversation, history, run);
        } catch (RuntimeException ex) {
            run.setStatus(AgentRunStatus.FAILED);
            run.setErrorCode(ex.getClass().getSimpleName());
            run.setErrorMessage(ex.getMessage());
            agentRunRepository.save(run);
            throw ex;
        }
        return finishRun(conversation, run, result);
    }

    private MessageView finishRun(ConversationEntity conversation, AgentRunEntity run, AgentResult result) {
        run.setCompletedOperations(run.getCompletedOperations() + result.getToolCalls().size());
        run.setSummary(result.getReply());
        if (!result.isCancelled()) {
            run.setStatus(AgentRunStatus.COMPLETED);
        }
        agentRunRepository.save(run);
        return toView(saveMessage(conversation, run.getId(), "assistant", result.getReply()));
    }

    @SuppressWarnings("unchecked")
    private AgentResult runAgentLoop(ConversationEntity conversation, List<ChatMessage> history, AgentRunEntity run) {
        List<OpenAiToolDefinition> tools = agentTools.toolDefinitions(run.getMode(), conversation.getEndpointId() != null);
        AgentResult result = new AgentResult();

        while (true) {
            if (isRunCancelled(run)) {
                result.setCancelled(true);
                return result;
            }
            ChatCompletionResponse response = client.chatWithTools(history, tools);
            if (response == null || response.getChoices() == null || response.getChoices().isEmpty()) {
                result.setReply("");
                return result;
            }
            ChatCompletionMessage llmMessage = response.getChoices().get(0).getMessage();
            String content = llmMessage.getContent() == null ? "" : llmMessage.getContent();
            List<ChatToolCall> toolCalls = llmMessage.getToolCalls();

            if (toolCalls == null || toolCalls.isEmpty()) {
                result.setReply(content);
                return result;
            }

            ChatMessage assistantMsg = new ChatMessage();
            assistantMsg.setRole("assistant");
            assistantMsg.setContent(content.isEmpty() ? null : content);
            assistantMsg.setToolCalls(toolCalls);
            history.add(assistantMsg);

            for (ChatToolCall toolCall : toolCalls) {
                if (isRunCancelled(run)) {
                    result.setCancelled(true);
                    return result;
                }
                String toolCallId = toolCall.getId();
                String fnName = toolCall.getFunction().getName();
                String fnArgsStr = toolCall.getFunction().getArguments();
                AgentRunOperationEntity operation = startOperation(run, result.getToolCalls().size() + 1, fnName, toolCallId, fnArgsStr);
                String toolResult;
                AgentRunOperationStatus operationStatus;
                if (MockxAgentTools.SUBMIT_MOCK_PLAN.equals(fnName)) {
                    try {
                        MockPlanView plan = submitMockPlan(conversation, fnArgsStr);
                        toolResult = JsonUtils.write(ToolExecutionResult.ok(plan));
                        operationStatus = AgentRunOperationStatus.COMPLETED;
                    } catch (RuntimeException ex) {
                        toolResult = JsonUtils.write(ToolExecutionResult.fail(ex.getMessage()));
                        operationStatus = AgentRunOperationStatus.FAILED;
                    }
                    completeOperation(operation, operationStatus, toolResult);
                    result.getToolCalls().add(new ToolCallView(toolCallId, fnName, fnArgsStr));
                    result.getToolResults().add(new ToolResultView(toolCallId, fnName, toolResult));
                    addToolResult(history, toolCallId, toolResult);
                    continue;
                }
                if (run.getMode() != AgentMode.BUILD) {
                    toolResult = JsonUtils.write(ToolExecutionResult.fail(
                            promptManager.get(PromptName.AGENT_PLAN_MODE_BLOCKED)));
                    completeOperation(operation, AgentRunOperationStatus.BLOCKED, toolResult);
                    result.getToolCalls().add(new ToolCallView(toolCallId, fnName, fnArgsStr));
                    result.getToolResults().add(new ToolResultView(toolCallId, fnName, toolResult));
                    addToolResult(history, toolCallId, toolResult);
                    continue;
                }
                Map<String, Object> fnArgs;
                try {
                    fnArgs = fnArgsStr.trim().isEmpty() ? new LinkedHashMap<>()
                            : JsonUtils.readMap(fnArgsStr);
                } catch (Exception e) {
                    toolResult = JsonUtils.write(ToolExecutionResult.fail("INVALID_TOOL_ARGUMENTS"));
                    completeOperation(operation, AgentRunOperationStatus.FAILED, toolResult);
                    result.getToolCalls().add(new ToolCallView(toolCallId, fnName, fnArgsStr));
                    result.getToolResults().add(new ToolResultView(toolCallId, fnName, toolResult));
                    addToolResult(history, toolCallId, toolResult);
                    continue;
                }
                toolResult = agentTools.execute(fnName, fnArgs, conversation.getServerId(), conversation.getEndpointId());
                completeOperation(operation, isToolFailure(toolResult) ? AgentRunOperationStatus.FAILED : AgentRunOperationStatus.COMPLETED,
                        toolResult);

                result.getToolCalls().add(new ToolCallView(toolCallId, fnName, fnArgsStr));
                result.getToolResults().add(new ToolResultView(toolCallId, fnName, toolResult));

                addToolResult(history, toolCallId, toolResult);
            }
        }
    }

    private boolean isRunCancelled(AgentRunEntity run) {
        if (run.getStatus() == AgentRunStatus.CANCELLED) {
            return true;
        }
        return run.getId() != null && agentRunRepository.findById(run.getId())
                .map(stored -> stored.getStatus() == AgentRunStatus.CANCELLED).orElse(false);
    }

    private void addToolResult(List<ChatMessage> history, String toolCallId, String toolResult) {
        ChatMessage toolResultMsg = new ChatMessage();
        toolResultMsg.setRole("tool");
        toolResultMsg.setToolCallId(toolCallId);
        toolResultMsg.setContent(toolResult);
        history.add(toolResultMsg);
    }

    public List<MessageView> listMessages(Long conversationId) {
        conversationForCurrentUser(conversationId);
        List<ConversationMessageEntity> messages = messageRepository.findByConversationIdOrderByIdAsc(conversationId);
        // Batch-load attachments for the whole conversation, then group by messageId (rule 22: no N+1).
        Long userId = SecurityUtils.currentUserId();
        Map<Long, List<MessageAttachmentView>> attachmentsByMessage = attachmentRepository.findByConversationId(conversationId).stream()
                .filter(attachment -> userId.equals(attachment.getUserId()))
                .filter(attachment -> attachment.getMessageId() != null)
                .collect(Collectors.groupingBy(AttachmentEntity::getMessageId,
                        Collectors.mapping(attachment -> new MessageAttachmentView(attachment.getId(), attachment.getName(),
                                attachment.getContentType(), attachment.getSizeBytes()), Collectors.toList())));
        return messages.stream()
                .map(message -> toView(message, attachmentsByMessage.getOrDefault(message.getId(), List.of())))
                .collect(Collectors.toList());
    }

    private List<ChatMessage> conversationHistory(ConversationEntity conversation, AgentMode mode) {
        List<ChatMessage> history = new ArrayList<>();
        String scope;
        if (conversation.getEndpointId() != null) {
            EndpointEntity endpoint = endpointService.getOrThrow(conversation.getEndpointId());
            scope = promptManager.render(PromptName.AGENT_SCENE_SCOPE,
                    new PromptVariable("SERVER_ID", String.valueOf(conversation.getServerId())),
                    new PromptVariable("ENDPOINT_ID", String.valueOf(endpoint.getId())),
                    new PromptVariable("ENDPOINT_ROUTE", JsonUtils.write(endpoint.getRoute())));
        } else {
            scope = promptManager.render(PromptName.AGENT_ENDPOINT_SCOPE,
                    new PromptVariable("SERVER_ID", String.valueOf(conversation.getServerId())));
        }
        ChatMessage systemMsg = new ChatMessage();
        systemMsg.setRole("system");
        systemMsg.setContent(promptManager.get(PromptName.AGENT_SYSTEM) + "\n\n"
                + promptManager.get(PromptName.AGENT_MODE_PREFIX + mode.name().toLowerCase()) + "\n\n" + scope + "\n\n"
                + promptManager.get(PromptName.AGENT_PROTOCOL_PREFIX + protocolSlug(conversation)));
        history.add(systemMsg);
        MockPlanView latestPlan = mockPlanService.latest(conversation.getId());
        if (latestPlan != null && latestPlan.getValidation() != null
                && "FAILED".equals(latestPlan.getValidation().getStatus())) {
            ChatMessage validation = new ChatMessage();
            validation.setRole("system");
            validation.setContent(promptManager.render(PromptName.AGENT_PLAN_VALIDATION,
                    new PromptVariable("VALIDATION", JsonUtils.write(latestPlan.getValidation()))));
            history.add(validation);
        }

        List<ConversationMessageEntity> messages = messageRepository.findByConversationIdOrderByIdAsc(conversation.getId());
        compactContext(conversation, messages);
        if (StringUtils.isNotBlank(conversation.getContextSummary())) {
            ChatMessage summary = new ChatMessage();
            summary.setRole("system");
            summary.setContent(conversation.getContextSummary());
            history.add(summary);
        }
        int characterBudget = (int) Math.floor(llmProperties.getModel().getContext() * 3L * 0.8d);
        int remainingCharacters = Math.max(0, characterBudget - history.stream()
                .mapToInt(this::conservativeCharacterCount).sum());
        int start = firstMessageAfterSummary(messages, conversation.getContextSummaryThroughMessageId());
        for (int index = messages.size() - 1; index >= start; index--) {
            ConversationMessageEntity message = messages.get(index);
            ChatMessage item = new ChatMessage();
            item.setRole(message.getRole());
            item.setContent("user".equals(message.getRole()) ? userContent(message) : message.getContent());
            int itemCharacters = conservativeCharacterCount(item);
            if (itemCharacters <= remainingCharacters) {
                history.add(1, item);
                remainingCharacters -= itemCharacters;
                addRunOperationsToHistory(history, message);
            }
        }
        return history;
    }

    private void addRunOperationsToHistory(List<ChatMessage> history, ConversationMessageEntity message) {
        if (!"assistant".equals(message.getRole()) || message.getAgentRunId() == null) return;
        List<AgentRunOperationEntity> operations = agentRunOperationRepository
                .findByAgentRunIdOrderBySequenceAsc(message.getAgentRunId());
        if (operations.isEmpty()) return;
        ChatMessage toolCalls = new ChatMessage();
        toolCalls.setRole("assistant");
        toolCalls.setToolCalls(operations.stream().map(operation -> new ChatToolCall(operation.getToolCallId(), "function",
                new ChatToolCallFunction(operation.getTool(), operation.getArguments()))).collect(Collectors.toList()));
        List<ChatMessage> restored = new ArrayList<>();
        restored.add(toolCalls);
        for (AgentRunOperationEntity operation : operations) {
            ChatMessage toolResult = new ChatMessage();
            toolResult.setRole("tool");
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
        StringBuilder source = new StringBuilder();
        if (StringUtils.isNotBlank(conversation.getContextSummary())) {
            source.append(conversation.getContextSummary()).append("\n\n");
        }
        for (int index = 0; index < summaryEnd; index++) {
            ConversationMessageEntity message = messages.get(index);
            if (summarizedThrough != null && message.getId() <= summarizedThrough) {
                continue;
            }
            source.append(message.getRole()).append(": ").append(message.getContent());
            if (message.getAgentRunId() != null) {
                source.append("\nTool results: ").append(JsonUtils.write(
                        agentRunOperationRepository.findByAgentRunIdOrderBySequenceAsc(message.getAgentRunId())));
            }
            source.append("\n\n");
        }
        if (source.length() == 0) {
            return;
        }
        ChatMessage system = new ChatMessage();
        system.setRole("system");
        system.setContent(promptManager.get(PromptName.AGENT_CONTEXT_SUMMARY_SYSTEM));
        ChatMessage content = new ChatMessage();
        content.setRole("user");
        content.setContent(source.toString());
        List<ChatMessage> summaryHistory = new ArrayList<>();
        summaryHistory.add(system);
        summaryHistory.add(content);
        conversation.setContextSummary(client.chat(summaryHistory));
        conversation.setContextSummaryThroughMessageId(lastIncluded.getId());
        conversationRepository.save(conversation);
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

    private Object userContent(ConversationMessageEntity message) {
        List<AttachmentEntity> attachments = attachmentRepository.findByMessageIdOrderByIdAsc(message.getId()).stream()
                .filter(attachment -> SecurityUtils.currentUserId().equals(attachment.getUserId()))
                .filter(attachment -> attachment.getParseStatus() == AttachmentParseStatus.READY)
                .collect(Collectors.toList());
        if (attachments.isEmpty()) {
            return message.getContent();
        }
        List<ChatContentPart> parts = new ArrayList<>();
        if (StringUtils.isNotBlank(message.getContent())) {
            parts.add(textPart(message.getContent()));
        }
        for (AttachmentEntity attachment : attachments) {
            if (isImage(attachment)) {
                if (!client.supportsVision()) {
                    throw new ServiceException(MockxErrorCodeEnum.LLM_NO_VISION);
                }
                parts.add(imagePart(attachment));
            } else {
                parts.add(textPart("[Attachment: " + attachment.getName() + "]\n"
                        + StringUtils.defaultString(attachment.getParsedText()) + "\n[End attachment: " + attachment.getName() + "]"));
            }
        }
        return parts;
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
        if (name.endsWith(".png")) return "image/png";
        if (name.endsWith(".webp")) return "image/webp";
        return "image/jpeg";
    }

    private String protocolSlug(ConversationEntity conversation) {
        return serverService.getOrThrow(conversation.getServerId()).getProtocol().name().toLowerCase();
    }

    private ConversationEntity conversationForCurrentUser(Long id) {
        ConversationEntity entity = conversationRepository.findById(id).orElseThrow(() -> new ServiceException(MockxErrorCodeEnum.CONVERSATION_NOT_FOUND));
        ensureCurrentUser(entity.getUserId());
        serverService.getOrThrow(entity.getServerId());
        return entity;
    }

    private ConversationEntity activeConversationForCurrentUser(Long id) {
        ConversationEntity conversation = conversationForCurrentUser(id);
        if (conversation.getStatus() == ConversationStatus.ARCHIVED) {
            throw new ServiceException(MockxErrorCodeEnum.CONVERSATION_ARCHIVED);
        }
        return conversation;
    }

    private void ensureCurrentUser(Long userId) {
        if (!SecurityUtils.currentUserId().equals(userId)) {
            throw new ServiceException(MockxErrorCodeEnum.CONVERSATION_FORBIDDEN);
        }
    }

    private ConversationMessageEntity saveMessage(ConversationEntity conversation, String role, String content) {
        return saveMessage(conversation, null, role, content);
    }

    private ConversationMessageEntity saveMessage(ConversationEntity conversation, Long agentRunId, String role, String content) {
        ConversationMessageEntity m = new ConversationMessageEntity();
        m.setConversationId(conversation.getId());
        m.setUserId(conversation.getUserId());
        m.setServerId(conversation.getServerId());
        m.setAgentRunId(agentRunId);
        m.setRole(role);
        m.setContent(content);
        return messageRepository.save(m);
    }

    private AgentRunEntity createRun(ConversationEntity conversation, AgentMode mode, Long mockPlanId) {
        return agentRunService.create(conversation, mode, mockPlanId);
    }

    private ConversationView toView(ConversationEntity e) {
        return new ConversationView(e.getId(), e.getServerId(), e.getEndpointId(), e.getTitle(), e.getStatus());
    }

    private AgentRunView toView(AgentRunEntity run) {
        return new AgentRunView(run.getId(), run.getStatus().name(), run.getMode().name(), run.getMockPlanId(),
                run.getCompletedOperations(), run.getSummary(), run.getErrorCode(), run.getErrorMessage(), run.getCreatedAt(), run.getUpdatedAt(),
                agentRunOperationRepository.findByAgentRunIdOrderBySequenceAsc(run.getId()).stream()
                        .map(this::toView)
                        .collect(Collectors.toList()));
    }

    private AgentRunOperationEntity startOperation(AgentRunEntity run, int sequence, String tool, String toolCallId, String arguments) {
        AgentRunOperationEntity operation = new AgentRunOperationEntity();
        operation.setAgentRunId(run.getId());
        operation.setSequence(sequence);
        operation.setTool(tool);
        operation.setToolCallId(toolCallId);
        operation.setArguments(arguments);
        operation.setStatus(AgentRunOperationStatus.RUNNING);
        operation.setResult("");
        operation.setStartedAt(LocalDateTime.now());
        AgentRunOperationEntity saved = agentRunOperationRepository.save(operation);
        return saved == null ? operation : saved;
    }

    private void completeOperation(AgentRunOperationEntity operation, AgentRunOperationStatus status, String result) {
        operation.setStatus(status);
        operation.setResult(result);
        operation.setCompletedAt(LocalDateTime.now());
        if (status == AgentRunOperationStatus.FAILED) {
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

    private MockPlanView submitMockPlan(ConversationEntity conversation, String arguments) {
        Map<String, Object> values = StringUtils.isBlank(arguments) ? Collections.<String, Object>emptyMap()
                : JsonUtils.readMap(arguments);
        MockPlan plan;
        try {
            plan = JsonUtils.convertValue(values.get("plan"), MockPlan.class);
        } catch (IllegalArgumentException e) {
            // 模型生成的字段类型不符（如把对象字段生成为数组）时返回明确业务错误而非 500
            throw new ServiceException(MockxErrorCodeEnum.MOCK_PLAN_INVALID);
        }
        return mockPlanService.createDraft(conversation, plan);
    }

    private AgentRunOperationView toView(AgentRunOperationEntity operation) {
        return new AgentRunOperationView(operation.getId(), operation.getSequence(), operation.getTool(), operation.getToolCallId(),
                operation.getArguments(), operation.getStatus().name(), operation.getResult(), operation.getStartedAt(),
                operation.getCompletedAt(), operation.getErrorCode(), operation.getErrorMessage());
    }

    private MessageView toView(ConversationMessageEntity e) {
        List<MessageAttachmentView> attachments = attachmentRepository.findByMessageIdOrderByIdAsc(e.getId()).stream()
                .filter(attachment -> SecurityUtils.currentUserId().equals(attachment.getUserId()))
                .map(attachment -> new MessageAttachmentView(attachment.getId(), attachment.getName(),
                        attachment.getContentType(), attachment.getSizeBytes()))
                .collect(Collectors.toList());
        return toView(e, attachments);
    }

    /** 由已取好的附件集合构造消息视图（列表路径批量化后复用，避免重复查询）。 */
    private MessageView toView(ConversationMessageEntity e, List<MessageAttachmentView> attachments) {
        return new MessageView(e.getId(), e.getAgentRunId(), e.getRole(), e.getContent(), attachments);
    }

}
