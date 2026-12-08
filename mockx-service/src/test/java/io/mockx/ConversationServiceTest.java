package io.mockx;
import io.mockx.service.response.llm.ChatResponse;
import org.junit.jupiter.api.BeforeAll;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.SerializationFeature;
import io.mockx.common.util.MatchUtils;

import io.mockx.common.util.JsonUtils;
import io.mockx.service.enums.ProtocolEnum;
import io.mockx.service.request.llm.ChatRequest;
import io.mockx.service.integration.llm.ChatCompletionChoice;
import io.mockx.service.integration.llm.ChatCompletionMessage;
import io.mockx.service.integration.llm.ChatCompletionResponse;
import io.mockx.service.integration.llm.ChatToolCall;
import io.mockx.service.integration.llm.ChatToolCallFunction;
import io.mockx.service.response.llm.ListMessageResponseItem;
import io.mockx.service.response.llm.MockPlan;
import io.mockx.service.response.llm.GetMockPlanResponse;
import io.mockx.service.request.llm.UpdateConversationRequest;
import io.mockx.service.config.LlmModel;
import io.mockx.service.config.LlmProperties;
import io.mockx.service.entity.ConversationEntity;
import io.mockx.service.entity.ConversationMessageEntity;
import io.mockx.service.enums.MessageRoleEnum;
import io.mockx.service.entity.AttachmentEntity;
import io.mockx.service.entity.AgentRunEntity;
import io.mockx.service.enums.AgentRunStatusEnum;
import io.mockx.service.entity.ServerEntity;
import io.mockx.service.enums.AttachmentParseStatusEnum;
import io.mockx.service.enums.ConversationStatusEnum;
import io.mockx.service.enums.AgentModeEnum;
import io.mockx.common.error.ServiceException;
import io.mockx.service.repository.ConversationMessageRepository;
import io.mockx.service.repository.ConversationRepository;
import io.mockx.service.repository.AttachmentRepository;
import io.mockx.service.repository.EndpointRepository;
import io.mockx.service.repository.AgentRunRepository;
import io.mockx.service.repository.AgentRunOperationRepository;
import io.mockx.service.security.UserPrincipal;
import io.mockx.service.service.AgentToolExecution;
import io.mockx.service.service.ConversationService;
import io.mockx.service.service.AttachmentService;
import io.mockx.service.service.AgentRunService;
import io.mockx.service.service.EndpointService;
import io.mockx.service.service.AgentToolHandler;
import io.mockx.service.integration.llm.LlmClient;
import io.mockx.service.service.PromptTemplateRegistry;
import io.mockx.service.service.ServerService;
import io.mockx.service.service.MockPlanService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import io.mockx.service.exception.ConversationErrorCodeEnum;
import io.mockx.service.integration.llm.ChatContentPart;
import io.mockx.service.integration.llm.ChatMessage;
import io.mockx.service.integration.llm.LlmClient;

class ConversationServiceTest {

    private static LlmProperties llmProperties() {
        LlmProperties properties = new LlmProperties();
        LlmModel model = new LlmModel();
        model.setContext(128000);
        properties.setModel(model);
        properties.setContextSummaryMessageLimit(20);
        properties.setContextSummaryRecentMessages(5);
        return properties;
    }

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
    void chatSavesRawAssistantReply() {
        ConversationRepository conversationRepository = mock(ConversationRepository.class);
        ConversationMessageRepository messageRepository = mock(ConversationMessageRepository.class);
        AttachmentRepository attachmentRepository = mock(AttachmentRepository.class);
        ServerService serverService = mock(ServerService.class);
        LlmClient client = mock(LlmClient.class);
        when(conversationRepository.findById(6L)).thenReturn(Optional.of(endpointConversation()));
        when(serverService.getOrThrow(4L)).thenReturn(httpServer());
        when(messageRepository.findByConversationIdOrderByIdAsc(6L)).thenReturn(Collections.emptyList());
        when(messageRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(client.chatWithTools(any(), any())).thenReturn(
                new io.mockx.service.integration.llm.ChatCompletionResponse(java.util.Collections.singletonList(
                        new io.mockx.service.integration.llm.ChatCompletionChoice(
                                new io.mockx.service.integration.llm.ChatCompletionMessage("assistant", "Which HTTP method should be used?", null)))));
        authenticate();
        ConversationService service = service(conversationRepository, messageRepository, attachmentRepository,
                mock(EndpointRepository.class), serverService, client);

        ChatResponse result = service.chat(6L, chatRequest("Create an endpoint"));

        assertThat(result.getRole()).isEqualTo("assistant");
        assertThat(result.getContent()).isEqualTo("Which HTTP method should be used?");
        ArgumentCaptor<ConversationMessageEntity> messages = ArgumentCaptor.forClass(ConversationMessageEntity.class);
        verify(messageRepository, org.mockito.Mockito.times(2)).save(messages.capture());
        assertThat(messages.getAllValues().get(0).getRole()).isEqualTo(MessageRoleEnum.USER);
        assertThat(messages.getAllValues().get(1).getRole()).isEqualTo(MessageRoleEnum.ASSISTANT);
        assertThat(messages.getAllValues().get(1).getContent()).isEqualTo("Which HTTP method should be used?");
    }

    @Test
    void chatIncludesParsedTextAttachmentsInContext() {
        ConversationRepository conversationRepository = mock(ConversationRepository.class);
        ConversationMessageRepository messageRepository = mock(ConversationMessageRepository.class);
        AttachmentRepository attachmentRepository = mock(AttachmentRepository.class);
        LlmClient client = mock(LlmClient.class);
        ServerService serverService = mock(ServerService.class);
        ConversationMessageEntity message = new ConversationMessageEntity();
        message.setId(20L);
        message.setRole(MessageRoleEnum.USER);
        message.setContent("Use this reference");
        AttachmentEntity attachment = new AttachmentEntity();
        attachment.setUserId(3L);
        attachment.setMessageId(20L);
        attachment.setName("contract.txt");
        attachment.setParseStatus(AttachmentParseStatusEnum.READY);
        attachment.setParsedText("GET /health");
        when(conversationRepository.findById(6L)).thenReturn(Optional.of(endpointConversation()));
        when(messageRepository.findByConversationIdOrderByIdAsc(6L)).thenReturn(Collections.singletonList(message));
        when(attachmentRepository.findByMessageIdInOrderByIdAsc(Collections.singletonList(20L)))
                .thenReturn(Collections.singletonList(attachment));
        when(serverService.getOrThrow(4L)).thenReturn(httpServer());
        when(client.chatWithTools(any(), any())).thenReturn(
                new io.mockx.service.integration.llm.ChatCompletionResponse(java.util.Collections.singletonList(
                        new io.mockx.service.integration.llm.ChatCompletionChoice(
                                new io.mockx.service.integration.llm.ChatCompletionMessage("assistant", "I need the expected response details.", null)))));
        when(messageRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        authenticate();
        ConversationService service = service(conversationRepository, messageRepository, attachmentRepository,
                mock(EndpointRepository.class), serverService, client);

        service.chat(6L, chatRequest("Use this reference"));

        ArgumentCaptor<List> historyCaptor = ArgumentCaptor.forClass(List.class);
        verify(client).chatWithTools(historyCaptor.capture(), any());
        io.mockx.service.integration.llm.ChatMessage userMessage = (io.mockx.service.integration.llm.ChatMessage) historyCaptor.getValue().get(1);
        java.util.List<?> parts = (java.util.List<?>) userMessage.getContent();
        io.mockx.service.integration.llm.ChatContentPart firstPart = (io.mockx.service.integration.llm.ChatContentPart) parts.get(0);
        assertThat(firstPart.getText()).isEqualTo("Use this reference");
        io.mockx.service.integration.llm.ChatContentPart secondPart = (io.mockx.service.integration.llm.ChatContentPart) parts.get(1);
        assertThat(secondPart.getText()).isEqualTo("[Attachment: contract.txt]\nGET /health\n[End attachment: contract.txt]");
    }

    @Test
    void planModeBlocksConfigurationToolCalls() {
        ConversationRepository conversationRepository = mock(ConversationRepository.class);
        ConversationMessageRepository messageRepository = mock(ConversationMessageRepository.class);
        AttachmentRepository attachmentRepository = mock(AttachmentRepository.class);
        ServerService serverService = mock(ServerService.class);
        LlmClient client = mock(LlmClient.class);
        AgentToolHandler agentTools = mock(AgentToolHandler.class);
        LlmProperties properties = llmProperties();
        AtomicInteger calls = new AtomicInteger();
        when(conversationRepository.findById(6L)).thenReturn(Optional.of(endpointConversation()));
        when(serverService.getOrThrow(4L)).thenReturn(httpServer());
        when(messageRepository.findByConversationIdOrderByIdAsc(6L)).thenReturn(Collections.emptyList());
        when(messageRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(agentTools.execute(any(AgentToolExecution.class))).thenReturn("{}");
        when(client.chatWithTools(any(), any())).thenAnswer(invocation -> {
            int call = calls.incrementAndGet();
            return call <= 9 ? toolResponse(call) : completionResponse("All endpoints have been created.");
        });
        authenticate();
        ConversationService service = service(conversationRepository, messageRepository, attachmentRepository,
                mock(EndpointRepository.class), serverService, client, properties, agentTools);

        ChatResponse result = service.chat(6L, chatRequest("Create all endpoints"));

        assertThat(result.getContent()).isEqualTo("All endpoints have been created.");
        verify(client, times(10)).chatWithTools(any(), any());
        verify(agentTools, never()).execute(argThat(execution -> "create_endpoint".equals(execution.functionName())));
    }

    @Test
    void directBuildExecutesAllToolCallsWithoutConfirmation() {
        ConversationRepository conversationRepository = mock(ConversationRepository.class);
        ConversationMessageRepository messageRepository = mock(ConversationMessageRepository.class);
        AttachmentRepository attachmentRepository = mock(AttachmentRepository.class);
        ServerService serverService = mock(ServerService.class);
        LlmClient client = mock(LlmClient.class);
        AgentToolHandler agentTools = mock(AgentToolHandler.class);
        AgentRunRepository agentRunRepository = mock(AgentRunRepository.class);
        when(conversationRepository.findById(6L)).thenReturn(Optional.of(endpointConversation()));
        when(serverService.getOrThrow(4L)).thenReturn(httpServer());
        when(messageRepository.findByConversationIdOrderByIdAsc(6L)).thenReturn(Collections.emptyList());
        when(messageRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(agentRunRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(agentTools.execute(any(AgentToolExecution.class))).thenReturn("{\"success\":true}");
        when(client.chatWithTools(any(), any())).thenReturn(toolResponse(1), toolResponse(2), completionResponse("Build complete."));
        authenticate();
        ConversationService service = new ConversationService(conversationRepository, messageRepository,
                attachmentRepository, mock(EndpointRepository.class), serverService, client,
                mock(EndpointService.class), mock(AttachmentService.class), llmProperties(), agentTools,
                agentRunRepository, agentRunService(agentRunRepository), mock(AgentRunOperationRepository.class), new PromptTemplateRegistry(), mock(MockPlanService.class));

        service.chat(6L, chatRequest("Create an endpoint", AgentModeEnum.BUILD));

        ArgumentCaptor<AgentRunEntity> runCaptor = ArgumentCaptor.forClass(AgentRunEntity.class);
        verify(agentRunRepository, times(2)).save(runCaptor.capture());
        assertThat(runCaptor.getValue().getMode()).isEqualTo(AgentModeEnum.BUILD);
        assertThat(runCaptor.getValue().getStatus()).isEqualTo(AgentRunStatusEnum.COMPLETED);
        verify(agentTools, times(2)).execute(argThat(execution -> "create_endpoint".equals(execution.functionName())));
    }

    @Test
    void executingPlanStartsLinkedBuildRun() {
        ConversationRepository conversationRepository = mock(ConversationRepository.class);
        ConversationMessageRepository messageRepository = mock(ConversationMessageRepository.class);
        AttachmentRepository attachmentRepository = mock(AttachmentRepository.class);
        ServerService serverService = mock(ServerService.class);
        LlmClient client = mock(LlmClient.class);
        AgentRunRepository agentRunRepository = mock(AgentRunRepository.class);
        MockPlanService mockPlanService = mock(MockPlanService.class);
        GetMockPlanResponse plan = new GetMockPlanResponse(8L, GetMockPlanResponse.STATUS_DRAFT, new MockPlan(), null, null, null);
        when(conversationRepository.findById(6L)).thenReturn(Optional.of(endpointConversation()));
        when(serverService.getOrThrow(4L)).thenReturn(httpServer());
        when(messageRepository.findByConversationIdOrderByIdAsc(6L)).thenReturn(Collections.emptyList());
        when(messageRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(agentRunRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(mockPlanService.getOwned(any(), eq(8L))).thenReturn(plan);
        when(client.chatWithTools(any(), any())).thenReturn(completionResponse("Build complete."));
        authenticate();
        ConversationService service = new ConversationService(conversationRepository, messageRepository,
                attachmentRepository, mock(EndpointRepository.class), serverService, client,
                mock(EndpointService.class), mock(AttachmentService.class), llmProperties(), mock(AgentToolHandler.class),
                agentRunRepository, agentRunService(agentRunRepository), mock(AgentRunOperationRepository.class), new PromptTemplateRegistry(), mockPlanService);

        service.executeMockPlan(6L, 8L);

        ArgumentCaptor<AgentRunEntity> runCaptor = ArgumentCaptor.forClass(AgentRunEntity.class);
        verify(agentRunRepository, times(2)).save(runCaptor.capture());
        assertThat(runCaptor.getValue().getMode()).isEqualTo(AgentModeEnum.BUILD);
        assertThat(runCaptor.getValue().getMockPlanId()).isEqualTo(8L);
    }

    @Test
    void cancelAgentRunMarksRunningRunCancelled() {
        ConversationRepository conversationRepository = mock(ConversationRepository.class);
        ServerService serverService = mock(ServerService.class);
        AgentRunRepository agentRunRepository = mock(AgentRunRepository.class);
        AgentRunEntity run = new AgentRunEntity();
        run.setStatus(AgentRunStatusEnum.RUNNING);
        when(conversationRepository.findById(6L)).thenReturn(Optional.of(endpointConversation()));
        when(serverService.getOrThrow(4L)).thenReturn(httpServer());
        when(agentRunRepository.findByIdAndConversationId(9L, 6L)).thenReturn(Optional.of(run));
        authenticate();
        ConversationService service = new ConversationService(conversationRepository, mock(ConversationMessageRepository.class),
                mock(AttachmentRepository.class), mock(EndpointRepository.class), serverService,
                mock(LlmClient.class), mock(EndpointService.class), mock(AttachmentService.class),
                llmProperties(), mock(AgentToolHandler.class), agentRunRepository, mock(AgentRunService.class),
                mock(AgentRunOperationRepository.class), new PromptTemplateRegistry(), mock(MockPlanService.class));

        service.cancelAgentRun(6L, 9L);

        assertThat(run.getStatus()).isEqualTo(AgentRunStatusEnum.CANCELLED);
        verify(agentRunRepository).save(run);
    }

    @Test
    void chatCompactsOlderMessagesBeforeCallingAgent() {
        ConversationRepository conversationRepository = mock(ConversationRepository.class);
        ConversationMessageRepository messageRepository = mock(ConversationMessageRepository.class);
        AttachmentRepository attachmentRepository = mock(AttachmentRepository.class);
        ServerService serverService = mock(ServerService.class);
        LlmClient client = mock(LlmClient.class);
        LlmProperties properties = llmProperties();
        properties.setContextSummaryMessageLimit(2);
        properties.setContextSummaryRecentMessages(1);
        ConversationEntity conversation = endpointConversation();
        when(conversationRepository.findById(6L)).thenReturn(Optional.of(conversation));
        when(serverService.getOrThrow(4L)).thenReturn(httpServer());
        when(serverService.resolveNamesByIds(any())).thenReturn(java.util.Map.of(4L, "svc"));
        when(messageRepository.findByConversationIdOrderByIdAsc(6L)).thenReturn(java.util.Arrays.asList(
                conversationMessage(1L, MessageRoleEnum.USER, "Create the payment endpoints"),
                conversationMessage(2L, MessageRoleEnum.ASSISTANT, "Creating endpoints"),
                conversationMessage(3L, MessageRoleEnum.ASSISTANT, "Created the first endpoint")));
        when(messageRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(client.chat(any())).thenReturn("Payment endpoints: one endpoint has been created; more remain.");
        when(client.chatWithTools(any(), any())).thenReturn(completionResponse("Continuing the remaining work."));
        authenticate();
        ConversationService service = service(conversationRepository, messageRepository, attachmentRepository,
                mock(EndpointRepository.class), serverService, client, properties, mock(AgentToolHandler.class));

        service.chat(6L, chatRequest("Continue"));

        assertThat(conversation.getContextSummaryThroughMessageId()).isEqualTo(2L);
        assertThat(conversation.getContextSummary()).isEqualTo("Payment endpoints: one endpoint has been created; more remain.");
        verify(client).chat(any());
    }

    @Test
    void pagesCurrentUsersConversations() {
        ConversationRepository conversationRepository = mock(ConversationRepository.class);
        ServerService serverService = mock(ServerService.class);
        ConversationEntity conversation = endpointConversation();
        conversation.setTitle("Paged conversation");
        ServerEntity server = httpServer();
        server.setName("Payments API");
        when(conversationRepository.searchByUserId(eq(3L), eq("payments"), eq(ConversationStatusEnum.ACTIVE), any()))
                .thenReturn(new PageImpl<>(Collections.singletonList(conversation)));
        when(serverService.getOrThrow(4L)).thenReturn(server);
        when(serverService.resolveNamesByIds(any())).thenReturn(java.util.Map.of(4L, "Payments API"));
        authenticate();
        ConversationService service = service(conversationRepository, mock(ConversationMessageRepository.class),
                mock(AttachmentRepository.class), mock(EndpointRepository.class), serverService, mock(LlmClient.class));

        assertThat(service.pageUserConversations(1, 10, " payments ", ConversationStatusEnum.ACTIVE) .items().get(0).getTitle()).isEqualTo("Paged conversation");
    }

    @Test
    void renamesCurrentUsersConversation() {
        ConversationRepository conversationRepository = mock(ConversationRepository.class);
        ServerService serverService = mock(ServerService.class);
        ConversationEntity conversation = endpointConversation();
        when(conversationRepository.findById(6L)).thenReturn(Optional.of(conversation));
        when(serverService.getOrThrow(4L)).thenReturn(httpServer());
        when(serverService.resolveNamesByIds(any())).thenReturn(java.util.Map.of(4L, "svc"));
        authenticate();
        ConversationService service = service(conversationRepository, mock(ConversationMessageRepository.class),
                mock(AttachmentRepository.class), mock(EndpointRepository.class), serverService,
                mock(LlmClient.class));
        UpdateConversationRequest request = new UpdateConversationRequest();
        request.setTitle("  Renamed conversation  ");

        assertThat(service.rename(6L, request).getTitle()).isEqualTo("Renamed conversation");
        assertThat(conversation.getTitle()).isEqualTo("Renamed conversation");
        verify(conversationRepository).save(conversation);
    }

    @Test
    void archivesAndRestoresCurrentUsersConversation() {
        ConversationRepository conversationRepository = mock(ConversationRepository.class);
        ServerService serverService = mock(ServerService.class);
        ConversationEntity conversation = endpointConversation();
        when(conversationRepository.findById(6L)).thenReturn(Optional.of(conversation));
        when(serverService.getOrThrow(4L)).thenReturn(httpServer());
        when(serverService.resolveNamesByIds(any())).thenReturn(java.util.Map.of(4L, "svc"));
        authenticate();
        ConversationService service = service(conversationRepository, mock(ConversationMessageRepository.class),
                mock(AttachmentRepository.class), mock(EndpointRepository.class), serverService,
                mock(LlmClient.class));

        assertThat(service.archive(6L).getStatus()).isEqualTo(ConversationStatusEnum.ARCHIVED);
        assertThat(service.restore(6L).getStatus()).isEqualTo(ConversationStatusEnum.ACTIVE);
        verify(conversationRepository, times(2)).save(conversation);
    }

    @Test
    void archivedConversationRejectsChat() {
        ConversationRepository conversationRepository = mock(ConversationRepository.class);
        ConversationMessageRepository messageRepository = mock(ConversationMessageRepository.class);
        ServerService serverService = mock(ServerService.class);
        ConversationEntity conversation = endpointConversation();
        conversation.setStatus(ConversationStatusEnum.ARCHIVED);
        when(conversationRepository.findById(6L)).thenReturn(Optional.of(conversation));
        when(serverService.getOrThrow(4L)).thenReturn(httpServer());
        when(serverService.resolveNamesByIds(any())).thenReturn(java.util.Map.of(4L, "svc"));
        authenticate();
        ConversationService service = service(conversationRepository, messageRepository,
                mock(AttachmentRepository.class), mock(EndpointRepository.class), serverService,
                mock(LlmClient.class));

        ServiceException exception = catchThrowableOfType(() -> service.chat(6L, chatRequest("Continue")), ServiceException.class);
        assertThat(exception).isNotNull();

        assertThat(exception.getErrorCode()).isEqualTo(ConversationErrorCodeEnum.CONVERSATION_ARCHIVED);
        verify(messageRepository, never()).save(any());
    }

    @Test
    void deletesConversationOwnedData() {
        ConversationRepository conversationRepository = mock(ConversationRepository.class);
        ConversationMessageRepository messageRepository = mock(ConversationMessageRepository.class);
        AttachmentService attachmentService = mock(AttachmentService.class);
        AgentRunRepository agentRunRepository = mock(AgentRunRepository.class);
        AgentRunOperationRepository operationRepository = mock(AgentRunOperationRepository.class);
        MockPlanService mockPlanService = mock(MockPlanService.class);
        ServerService serverService = mock(ServerService.class);
        ConversationEntity conversation = endpointConversation();
        AgentRunEntity run = new AgentRunEntity();
        run.setId(9L);
        when(conversationRepository.findById(6L)).thenReturn(Optional.of(conversation));
        when(serverService.getOrThrow(4L)).thenReturn(httpServer());
        when(serverService.resolveNamesByIds(any())).thenReturn(java.util.Map.of(4L, "svc"));
        when(agentRunRepository.findByConversationId(6L)).thenReturn(Collections.singletonList(run));
        authenticate();
        ConversationService service = new ConversationService(conversationRepository, messageRepository,
                mock(AttachmentRepository.class), mock(EndpointRepository.class), serverService,
                mock(LlmClient.class), mock(EndpointService.class), attachmentService,
                llmProperties(), mock(AgentToolHandler.class), agentRunRepository, mock(AgentRunService.class), operationRepository,
                new PromptTemplateRegistry(), mockPlanService);

        service.delete(6L);

        verify(attachmentService).deleteConversationAttachments(6L);
        verify(messageRepository).deleteByConversationId(6L);
        verify(mockPlanService).deleteByConversationId(6L);
        verify(operationRepository).deleteByAgentRunIdIn(Collections.singletonList(9L));
        verify(agentRunRepository).deleteByConversationId(6L);
        verify(conversationRepository).delete(conversation);
    }

    @Test
    void deleteByServerCascadesEveryConversation() {
        ConversationRepository conversationRepository = mock(ConversationRepository.class);
        ConversationMessageRepository messageRepository = mock(ConversationMessageRepository.class);
        AttachmentService attachmentService = mock(AttachmentService.class);
        AgentRunRepository agentRunRepository = mock(AgentRunRepository.class);
        AgentRunOperationRepository operationRepository = mock(AgentRunOperationRepository.class);
        MockPlanService mockPlanService = mock(MockPlanService.class);
        ConversationEntity first = new ConversationEntity();
        first.setId(10L);
        ConversationEntity second = new ConversationEntity();
        second.setId(11L);
        AgentRunEntity run = new AgentRunEntity();
        run.setId(9L);
        when(conversationRepository.findByServerId(5L)).thenReturn(List.of(first, second));
        when(agentRunRepository.findByConversationId(10L)).thenReturn(Collections.singletonList(run));
        when(agentRunRepository.findByConversationId(11L)).thenReturn(Collections.emptyList());
        ConversationService service = new ConversationService(conversationRepository, messageRepository,
                mock(AttachmentRepository.class), mock(EndpointRepository.class), mock(ServerService.class),
                mock(LlmClient.class), mock(EndpointService.class), attachmentService,
                llmProperties(), mock(AgentToolHandler.class), agentRunRepository, mock(AgentRunService.class), operationRepository,
                new PromptTemplateRegistry(), mockPlanService);

        service.deleteByServer(5L);

        verify(attachmentService).deleteConversationAttachments(10L);
        verify(attachmentService).deleteConversationAttachments(11L);
        verify(messageRepository).deleteByConversationId(10L);
        verify(messageRepository).deleteByConversationId(11L);
        verify(mockPlanService).deleteByConversationId(10L);
        verify(mockPlanService).deleteByConversationId(11L);
        verify(operationRepository).deleteByAgentRunIdIn(Collections.singletonList(9L));
        verify(agentRunRepository).deleteByConversationId(10L);
        verify(agentRunRepository).deleteByConversationId(11L);
        verify(conversationRepository).delete(first);
        verify(conversationRepository).delete(second);
    }

    @Test
    void deleteByServerWithoutConversationsTouchesNothing() {
        ConversationRepository conversationRepository = mock(ConversationRepository.class);
        ConversationMessageRepository messageRepository = mock(ConversationMessageRepository.class);
        AttachmentService attachmentService = mock(AttachmentService.class);
        when(conversationRepository.findByServerId(5L)).thenReturn(Collections.emptyList());
        ConversationService service = new ConversationService(conversationRepository, messageRepository,
                mock(AttachmentRepository.class), mock(EndpointRepository.class), mock(ServerService.class),
                mock(LlmClient.class), mock(EndpointService.class), attachmentService,
                llmProperties(), mock(AgentToolHandler.class), mock(AgentRunRepository.class), mock(AgentRunService.class),
                mock(AgentRunOperationRepository.class), new PromptTemplateRegistry(), mock(MockPlanService.class));

        service.deleteByServer(5L);

        verify(attachmentService, never()).deleteConversationAttachments(org.mockito.ArgumentMatchers.anyLong());
        verify(messageRepository, never()).deleteByConversationId(org.mockito.ArgumentMatchers.anyLong());
        verify(conversationRepository, never()).delete(org.mockito.ArgumentMatchers.any(ConversationEntity.class));
    }

    private static ConversationService service(ConversationRepository conversationRepository,
                                               ConversationMessageRepository messageRepository,
                                                AttachmentRepository attachmentRepository,
                                               EndpointRepository endpointRepository,
                                                ServerService serverService,
                                                LlmClient client) {
        return new ConversationService(conversationRepository, messageRepository, attachmentRepository,
                endpointRepository, serverService, client, mock(EndpointService.class), mock(AttachmentService.class),
                llmProperties(), mock(AgentToolHandler.class), mock(AgentRunRepository.class), agentRunService(), mock(AgentRunOperationRepository.class), new PromptTemplateRegistry(), mock(MockPlanService.class));
    }

    private static ConversationService service(ConversationRepository conversationRepository,
                                                ConversationMessageRepository messageRepository,
                                                AttachmentRepository attachmentRepository,
                                                EndpointRepository endpointRepository,
                                                ServerService serverService,
                                                LlmClient client,
                                                LlmProperties properties,
                                                AgentToolHandler agentTools) {
        return new ConversationService(conversationRepository, messageRepository, attachmentRepository,
                endpointRepository, serverService, client, mock(EndpointService.class), mock(AttachmentService.class),
                properties, agentTools, mock(AgentRunRepository.class), agentRunService(), mock(AgentRunOperationRepository.class), new PromptTemplateRegistry(), mock(MockPlanService.class));
    }

    private static ConversationEntity endpointConversation() {
        ConversationEntity conversation = new ConversationEntity();
        conversation.setId(6L);
        conversation.setUserId(3L);
        conversation.setServerId(4L);
        return conversation;
    }

    private static AgentRunService agentRunService() {
        AgentRunService service = mock(AgentRunService.class);
        when(service.create(any(), any(), org.mockito.ArgumentMatchers.nullable(Long.class))).thenAnswer(invocation -> {
            ConversationEntity conversation = invocation.getArgument(0);
            AgentRunEntity run = new AgentRunEntity();
            run.setId(1L);
            run.setConversationId(conversation.getId());
            run.setStatus(AgentRunStatusEnum.RUNNING);
            run.setMode(invocation.getArgument(1));
            run.setCompletedOperations(0);
            return run;
        });
        return service;
    }

    private static AgentRunService agentRunService(AgentRunRepository repository) {
        AgentRunService service = mock(AgentRunService.class);
        when(service.create(any(), any(), org.mockito.ArgumentMatchers.nullable(Long.class))).thenAnswer(invocation -> repository.save(newAgentRun(invocation)));
        return service;
    }

    private static AgentRunEntity newAgentRun(org.mockito.invocation.InvocationOnMock invocation) {
        ConversationEntity conversation = invocation.getArgument(0);
        AgentRunEntity run = new AgentRunEntity();
        run.setConversationId(conversation.getId());
        run.setStatus(AgentRunStatusEnum.RUNNING);
        run.setMode(invocation.getArgument(1));
        run.setMockPlanId(invocation.getArgument(2));
        run.setCompletedOperations(0);
        return run;
    }

    private static ServerEntity httpServer() {
        ServerEntity server = new ServerEntity();
        server.setProtocol(ProtocolEnum.HTTP);
        return server;
    }

    private static ChatRequest chatRequest(String content) {
        return chatRequest(content, AgentModeEnum.PLAN);
    }

    private static ChatRequest chatRequest(String content, AgentModeEnum mode) {
        ChatRequest request = new ChatRequest();
        request.setContent(content);
        request.setMode(mode);
        return request;
    }

    private static ConversationMessageEntity conversationMessage(Long id, MessageRoleEnum role, String content) {
        ConversationMessageEntity message = new ConversationMessageEntity();
        message.setId(id);
        message.setRole(role);
        message.setContent(content);
        return message;
    }

    private static ChatCompletionResponse toolResponse(int sequence) {
        ChatToolCall toolCall = new ChatToolCall("call", "function",
                new ChatToolCallFunction("create_endpoint", "{\"path\":\"/endpoint-" + sequence + "\"}"));
        return completionResponse(new ChatCompletionMessage("assistant", null, Collections.singletonList(toolCall)));
    }

    private static ChatCompletionResponse completionResponse(String content) {
        return completionResponse(new ChatCompletionMessage("assistant", content, null));
    }

    private static ChatCompletionResponse completionResponse(ChatCompletionMessage message) {
        return new ChatCompletionResponse(Collections.singletonList(new ChatCompletionChoice(message)));
    }

    private static void authenticate() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(new UserPrincipal(3L, "user", null), null));
    }
}
