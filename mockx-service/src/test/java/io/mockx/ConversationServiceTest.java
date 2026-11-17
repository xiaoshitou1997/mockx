package io.mockx;

import io.mockx.util.JsonUtils;
import io.mockx.enums.Protocol;
import io.mockx.dto.llm.ChatRequest;
import io.mockx.dto.llm.ChatCompletionChoice;
import io.mockx.dto.llm.ChatCompletionMessage;
import io.mockx.dto.llm.ChatCompletionResponse;
import io.mockx.dto.llm.ChatToolCall;
import io.mockx.dto.llm.ChatToolCallFunction;
import io.mockx.dto.llm.MessageView;
import io.mockx.dto.llm.MockPlan;
import io.mockx.dto.llm.MockPlanView;
import io.mockx.dto.llm.UpdateConversationRequest;
import io.mockx.config.LlmProperties;
import io.mockx.entity.ConversationEntity;
import io.mockx.entity.ConversationMessageEntity;
import io.mockx.entity.AttachmentEntity;
import io.mockx.entity.AgentRunEntity;
import io.mockx.enums.AgentRunStatus;
import io.mockx.entity.ServerEntity;
import io.mockx.enums.AttachmentParseStatus;
import io.mockx.enums.ConversationStatus;
import io.mockx.enums.AgentMode;
import io.mockx.exception.BizException;
import io.mockx.exception.ErrorCode;
import io.mockx.repository.ConversationMessageRepository;
import io.mockx.repository.ConversationRepository;
import io.mockx.repository.AttachmentRepository;
import io.mockx.repository.EndpointRepository;
import io.mockx.repository.AgentRunRepository;
import io.mockx.repository.AgentRunOperationRepository;
import io.mockx.security.UserPrincipal;
import io.mockx.service.ConversationService;
import io.mockx.service.AttachmentService;
import io.mockx.service.AgentRunService;
import io.mockx.service.EndpointService;
import io.mockx.service.MockxAgentTools;
import io.mockx.service.OpenAiCompatibleClient;
import io.mockx.service.PromptManager;
import io.mockx.service.ServerService;
import io.mockx.service.MockPlanService;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ConversationServiceTest {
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
        OpenAiCompatibleClient client = mock(OpenAiCompatibleClient.class);
        when(conversationRepository.findById(6L)).thenReturn(Optional.of(endpointConversation()));
        when(serverService.getOrThrow(4L)).thenReturn(httpServer());
        when(messageRepository.findByConversationIdOrderByIdAsc(6L)).thenReturn(Collections.emptyList());
        when(messageRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(client.chatWithTools(any(), any())).thenReturn(
                new io.mockx.dto.llm.ChatCompletionResponse(java.util.Collections.singletonList(
                        new io.mockx.dto.llm.ChatCompletionChoice(
                                new io.mockx.dto.llm.ChatCompletionMessage("assistant", "Which HTTP method should be used?", null)))));
        authenticate();
        ConversationService service = service(conversationRepository, messageRepository, attachmentRepository,
                mock(EndpointRepository.class), serverService, client);

        MessageView result = service.chat(6L, chatRequest("Create an endpoint"));

        assertEquals("assistant", result.getRole());
        assertEquals("Which HTTP method should be used?", result.getContent());
        ArgumentCaptor<ConversationMessageEntity> messages = ArgumentCaptor.forClass(ConversationMessageEntity.class);
        verify(messageRepository, org.mockito.Mockito.times(2)).save(messages.capture());
        assertEquals("user", messages.getAllValues().get(0).getRole());
        assertEquals("assistant", messages.getAllValues().get(1).getRole());
        assertEquals("Which HTTP method should be used?", messages.getAllValues().get(1).getContent());
    }

    @Test
    void chatIncludesParsedTextAttachmentsInContext() {
        ConversationRepository conversationRepository = mock(ConversationRepository.class);
        ConversationMessageRepository messageRepository = mock(ConversationMessageRepository.class);
        AttachmentRepository attachmentRepository = mock(AttachmentRepository.class);
        OpenAiCompatibleClient client = mock(OpenAiCompatibleClient.class);
        ServerService serverService = mock(ServerService.class);
        ConversationMessageEntity message = new ConversationMessageEntity();
        message.setId(20L);
        message.setRole("user");
        message.setContent("Use this reference");
        AttachmentEntity attachment = new AttachmentEntity();
        attachment.setUserId(3L);
        attachment.setMessageId(20L);
        attachment.setName("contract.txt");
        attachment.setParseStatus(AttachmentParseStatus.READY);
        attachment.setParsedText("GET /health");
        when(conversationRepository.findById(6L)).thenReturn(Optional.of(endpointConversation()));
        when(messageRepository.findByConversationIdOrderByIdAsc(6L)).thenReturn(Collections.singletonList(message));
        when(attachmentRepository.findByMessageIdOrderByIdAsc(20L)).thenReturn(Collections.singletonList(attachment));
        when(serverService.getOrThrow(4L)).thenReturn(httpServer());
        when(client.chatWithTools(any(), any())).thenReturn(
                new io.mockx.dto.llm.ChatCompletionResponse(java.util.Collections.singletonList(
                        new io.mockx.dto.llm.ChatCompletionChoice(
                                new io.mockx.dto.llm.ChatCompletionMessage("assistant", "I need the expected response details.", null)))));
        when(messageRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        authenticate();
        ConversationService service = service(conversationRepository, messageRepository, attachmentRepository,
                mock(EndpointRepository.class), serverService, client);

        service.chat(6L, chatRequest("Use this reference"));

        ArgumentCaptor<List> historyCaptor = ArgumentCaptor.forClass(List.class);
        verify(client).chatWithTools(historyCaptor.capture(), any());
        io.mockx.dto.llm.ChatMessage userMessage = (io.mockx.dto.llm.ChatMessage) historyCaptor.getValue().get(1);
        java.util.List<?> parts = (java.util.List<?>) userMessage.getContent();
        io.mockx.dto.llm.ChatContentPart firstPart = (io.mockx.dto.llm.ChatContentPart) parts.get(0);
        assertEquals("Use this reference", firstPart.getText());
        io.mockx.dto.llm.ChatContentPart secondPart = (io.mockx.dto.llm.ChatContentPart) parts.get(1);
        assertEquals("[Attachment: contract.txt]\nGET /health\n[End attachment: contract.txt]",
                secondPart.getText());
    }

    @Test
    void planModeBlocksConfigurationToolCalls() {
        ConversationRepository conversationRepository = mock(ConversationRepository.class);
        ConversationMessageRepository messageRepository = mock(ConversationMessageRepository.class);
        AttachmentRepository attachmentRepository = mock(AttachmentRepository.class);
        ServerService serverService = mock(ServerService.class);
        OpenAiCompatibleClient client = mock(OpenAiCompatibleClient.class);
        MockxAgentTools agentTools = mock(MockxAgentTools.class);
        LlmProperties properties = new LlmProperties();
        AtomicInteger calls = new AtomicInteger();
        when(conversationRepository.findById(6L)).thenReturn(Optional.of(endpointConversation()));
        when(serverService.getOrThrow(4L)).thenReturn(httpServer());
        when(messageRepository.findByConversationIdOrderByIdAsc(6L)).thenReturn(Collections.emptyList());
        when(messageRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(agentTools.execute(any(), any(), any(), any())).thenReturn("{}");
        when(client.chatWithTools(any(), any())).thenAnswer(invocation -> {
            int call = calls.incrementAndGet();
            return call <= 9 ? toolResponse(call) : completionResponse("All endpoints have been created.");
        });
        authenticate();
        ConversationService service = service(conversationRepository, messageRepository, attachmentRepository,
                mock(EndpointRepository.class), serverService, client, properties, agentTools);

        MessageView result = service.chat(6L, chatRequest("Create all endpoints"));

        assertEquals("All endpoints have been created.", result.getContent());
        verify(client, times(10)).chatWithTools(any(), any());
        verify(agentTools, never()).execute(eq("create_endpoint"), any(), any(), any());
    }

    @Test
    void directBuildExecutesAllToolCallsWithoutConfirmation() {
        ConversationRepository conversationRepository = mock(ConversationRepository.class);
        ConversationMessageRepository messageRepository = mock(ConversationMessageRepository.class);
        AttachmentRepository attachmentRepository = mock(AttachmentRepository.class);
        ServerService serverService = mock(ServerService.class);
        OpenAiCompatibleClient client = mock(OpenAiCompatibleClient.class);
        MockxAgentTools agentTools = mock(MockxAgentTools.class);
        AgentRunRepository agentRunRepository = mock(AgentRunRepository.class);
        when(conversationRepository.findById(6L)).thenReturn(Optional.of(endpointConversation()));
        when(serverService.getOrThrow(4L)).thenReturn(httpServer());
        when(messageRepository.findByConversationIdOrderByIdAsc(6L)).thenReturn(Collections.emptyList());
        when(messageRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(agentRunRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(agentTools.execute(any(), any(), any(), any())).thenReturn("{\"success\":true}");
        when(client.chatWithTools(any(), any())).thenReturn(toolResponse(1), toolResponse(2), completionResponse("Build complete."));
        authenticate();
        ConversationService service = new ConversationService(conversationRepository, messageRepository,
                attachmentRepository, mock(EndpointRepository.class), serverService, client,
                mock(EndpointService.class), mock(AttachmentService.class), new LlmProperties(), agentTools,
                agentRunRepository, agentRunService(agentRunRepository), mock(AgentRunOperationRepository.class), new PromptManager(), mock(MockPlanService.class));

        service.chat(6L, chatRequest("Create an endpoint", AgentMode.BUILD));

        ArgumentCaptor<AgentRunEntity> runCaptor = ArgumentCaptor.forClass(AgentRunEntity.class);
        verify(agentRunRepository, times(2)).save(runCaptor.capture());
        assertEquals(AgentMode.BUILD, runCaptor.getValue().getMode());
        assertEquals(AgentRunStatus.COMPLETED, runCaptor.getValue().getStatus());
        verify(agentTools, times(2)).execute(eq("create_endpoint"), any(), any(), any());
    }

    @Test
    void executingPlanStartsLinkedBuildRun() {
        ConversationRepository conversationRepository = mock(ConversationRepository.class);
        ConversationMessageRepository messageRepository = mock(ConversationMessageRepository.class);
        AttachmentRepository attachmentRepository = mock(AttachmentRepository.class);
        ServerService serverService = mock(ServerService.class);
        OpenAiCompatibleClient client = mock(OpenAiCompatibleClient.class);
        AgentRunRepository agentRunRepository = mock(AgentRunRepository.class);
        MockPlanService mockPlanService = mock(MockPlanService.class);
        MockPlanView plan = new MockPlanView(8L, MockPlanView.STATUS_DRAFT, new MockPlan(), null, null, null);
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
                mock(EndpointService.class), mock(AttachmentService.class), new LlmProperties(), mock(MockxAgentTools.class),
                agentRunRepository, agentRunService(agentRunRepository), mock(AgentRunOperationRepository.class), new PromptManager(), mockPlanService);

        service.executeMockPlan(6L, 8L);

        ArgumentCaptor<AgentRunEntity> runCaptor = ArgumentCaptor.forClass(AgentRunEntity.class);
        verify(agentRunRepository, times(2)).save(runCaptor.capture());
        assertEquals(AgentMode.BUILD, runCaptor.getValue().getMode());
        assertEquals(8L, runCaptor.getValue().getMockPlanId());
    }

    @Test
    void cancelAgentRunMarksRunningRunCancelled() {
        ConversationRepository conversationRepository = mock(ConversationRepository.class);
        ServerService serverService = mock(ServerService.class);
        AgentRunRepository agentRunRepository = mock(AgentRunRepository.class);
        AgentRunEntity run = new AgentRunEntity();
        run.setStatus(AgentRunStatus.RUNNING);
        when(conversationRepository.findById(6L)).thenReturn(Optional.of(endpointConversation()));
        when(serverService.getOrThrow(4L)).thenReturn(httpServer());
        when(agentRunRepository.findByIdAndConversationId(9L, 6L)).thenReturn(Optional.of(run));
        authenticate();
        ConversationService service = new ConversationService(conversationRepository, mock(ConversationMessageRepository.class),
                mock(AttachmentRepository.class), mock(EndpointRepository.class), serverService,
                mock(OpenAiCompatibleClient.class), mock(EndpointService.class), mock(AttachmentService.class),
                new LlmProperties(), mock(MockxAgentTools.class), agentRunRepository, mock(AgentRunService.class),
                mock(AgentRunOperationRepository.class), new PromptManager(), mock(MockPlanService.class));

        service.cancelAgentRun(6L, 9L);

        assertEquals(AgentRunStatus.CANCELLED, run.getStatus());
        verify(agentRunRepository).save(run);
    }

    @Test
    void chatCompactsOlderMessagesBeforeCallingAgent() {
        ConversationRepository conversationRepository = mock(ConversationRepository.class);
        ConversationMessageRepository messageRepository = mock(ConversationMessageRepository.class);
        AttachmentRepository attachmentRepository = mock(AttachmentRepository.class);
        ServerService serverService = mock(ServerService.class);
        OpenAiCompatibleClient client = mock(OpenAiCompatibleClient.class);
        LlmProperties properties = new LlmProperties();
        properties.setContextSummaryMessageLimit(2);
        properties.setContextSummaryRecentMessages(1);
        ConversationEntity conversation = endpointConversation();
        when(conversationRepository.findById(6L)).thenReturn(Optional.of(conversation));
        when(serverService.getOrThrow(4L)).thenReturn(httpServer());
        when(messageRepository.findByConversationIdOrderByIdAsc(6L)).thenReturn(java.util.Arrays.asList(
                conversationMessage(1L, "user", "Create the payment endpoints"),
                conversationMessage(2L, "assistant", "Creating endpoints"),
                conversationMessage(3L, "assistant", "Created the first endpoint")));
        when(messageRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(client.chat(any())).thenReturn("Payment endpoints: one endpoint has been created; more remain.");
        when(client.chatWithTools(any(), any())).thenReturn(completionResponse("Continuing the remaining work."));
        authenticate();
        ConversationService service = service(conversationRepository, messageRepository, attachmentRepository,
                mock(EndpointRepository.class), serverService, client, properties, mock(MockxAgentTools.class));

        service.chat(6L, chatRequest("Continue"));

        assertEquals(2L, conversation.getContextSummaryThroughMessageId());
        assertEquals("Payment endpoints: one endpoint has been created; more remain.", conversation.getContextSummary());
        verify(client).chat(any());
    }

    @Test
    void chatRejectsImageAttachmentWhenModelDoesNotSupportVision() {
        ConversationRepository conversationRepository = mock(ConversationRepository.class);
        ConversationMessageRepository messageRepository = mock(ConversationMessageRepository.class);
        AttachmentRepository attachmentRepository = mock(AttachmentRepository.class);
        OpenAiCompatibleClient client = mock(OpenAiCompatibleClient.class);
        ServerService serverService = mock(ServerService.class);
        ConversationMessageEntity message = new ConversationMessageEntity();
        message.setId(20L);
        message.setRole("user");
        message.setContent("Use this image");
        AttachmentEntity image = new AttachmentEntity();
        image.setUserId(3L);
        image.setName("diagram.png");
        image.setContentType("image/png");
        image.setParseStatus(AttachmentParseStatus.READY);
        when(conversationRepository.findById(6L)).thenReturn(Optional.of(endpointConversation()));
        when(serverService.getOrThrow(4L)).thenReturn(httpServer());
        when(messageRepository.findByConversationIdOrderByIdAsc(6L)).thenReturn(Collections.singletonList(message));
        when(attachmentRepository.findByMessageIdOrderByIdAsc(20L)).thenReturn(Collections.singletonList(image));
        when(client.supportsVision()).thenReturn(false);
        authenticate();
        ConversationService service = service(conversationRepository, messageRepository, attachmentRepository,
                mock(EndpointRepository.class), serverService, client);

        BizException exception = assertThrows(BizException.class, () -> service.chat(6L, chatRequest("Use this image")));

        assertEquals(ErrorCode.LLM_NO_VISION, exception.getErrorCode());
        verify(client, never()).chat(any());
    }

    @Test
    void pagesCurrentUsersConversations() {
        ConversationRepository conversationRepository = mock(ConversationRepository.class);
        ServerService serverService = mock(ServerService.class);
        ConversationEntity conversation = endpointConversation();
        conversation.setTitle("Paged conversation");
        ServerEntity server = httpServer();
        server.setName("Payments API");
        when(conversationRepository.searchByUserId(eq(3L), eq("payments"), eq(ConversationStatus.ACTIVE), any()))
                .thenReturn(new PageImpl<>(Collections.singletonList(conversation)));
        when(serverService.getOrThrow(4L)).thenReturn(server);
        authenticate();
        ConversationService service = service(conversationRepository, mock(ConversationMessageRepository.class),
                mock(AttachmentRepository.class), mock(EndpointRepository.class), serverService, mock(OpenAiCompatibleClient.class));

        assertEquals("Paged conversation",
                service.pageUserConversations(1, 10, " payments ", ConversationStatus.ACTIVE)
                        .getRecords().get(0).getTitle());
    }

    @Test
    void renamesCurrentUsersConversation() {
        ConversationRepository conversationRepository = mock(ConversationRepository.class);
        ServerService serverService = mock(ServerService.class);
        ConversationEntity conversation = endpointConversation();
        when(conversationRepository.findById(6L)).thenReturn(Optional.of(conversation));
        when(serverService.getOrThrow(4L)).thenReturn(httpServer());
        authenticate();
        ConversationService service = service(conversationRepository, mock(ConversationMessageRepository.class),
                mock(AttachmentRepository.class), mock(EndpointRepository.class), serverService,
                mock(OpenAiCompatibleClient.class));
        UpdateConversationRequest request = new UpdateConversationRequest();
        request.setTitle("  Renamed conversation  ");

        assertEquals("Renamed conversation", service.rename(6L, request).getTitle());
        assertEquals("Renamed conversation", conversation.getTitle());
        verify(conversationRepository).save(conversation);
    }

    @Test
    void archivesAndRestoresCurrentUsersConversation() {
        ConversationRepository conversationRepository = mock(ConversationRepository.class);
        ServerService serverService = mock(ServerService.class);
        ConversationEntity conversation = endpointConversation();
        when(conversationRepository.findById(6L)).thenReturn(Optional.of(conversation));
        when(serverService.getOrThrow(4L)).thenReturn(httpServer());
        authenticate();
        ConversationService service = service(conversationRepository, mock(ConversationMessageRepository.class),
                mock(AttachmentRepository.class), mock(EndpointRepository.class), serverService,
                mock(OpenAiCompatibleClient.class));

        assertEquals(ConversationStatus.ARCHIVED, service.archive(6L).getStatus());
        assertEquals(ConversationStatus.ACTIVE, service.restore(6L).getStatus());
        verify(conversationRepository, times(2)).save(conversation);
    }

    @Test
    void archivedConversationRejectsChat() {
        ConversationRepository conversationRepository = mock(ConversationRepository.class);
        ConversationMessageRepository messageRepository = mock(ConversationMessageRepository.class);
        ServerService serverService = mock(ServerService.class);
        ConversationEntity conversation = endpointConversation();
        conversation.setStatus(ConversationStatus.ARCHIVED);
        when(conversationRepository.findById(6L)).thenReturn(Optional.of(conversation));
        when(serverService.getOrThrow(4L)).thenReturn(httpServer());
        authenticate();
        ConversationService service = service(conversationRepository, messageRepository,
                mock(AttachmentRepository.class), mock(EndpointRepository.class), serverService,
                mock(OpenAiCompatibleClient.class));

        BizException exception = assertThrows(BizException.class,
                () -> service.chat(6L, chatRequest("Continue")));

        assertEquals(ErrorCode.CONVERSATION_ARCHIVED, exception.getErrorCode());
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
        when(agentRunRepository.findByConversationId(6L)).thenReturn(Collections.singletonList(run));
        authenticate();
        ConversationService service = new ConversationService(conversationRepository, messageRepository,
                mock(AttachmentRepository.class), mock(EndpointRepository.class), serverService,
                mock(OpenAiCompatibleClient.class), mock(EndpointService.class), attachmentService,
                new LlmProperties(), mock(MockxAgentTools.class), agentRunRepository, mock(AgentRunService.class), operationRepository,
                new PromptManager(), mockPlanService);

        service.delete(6L);

        verify(attachmentService).deleteConversationAttachments(6L);
        verify(messageRepository).deleteByConversationId(6L);
        verify(mockPlanService).deleteByConversationId(6L);
        verify(operationRepository).deleteByAgentRunIdIn(Collections.singletonList(9L));
        verify(agentRunRepository).deleteByConversationId(6L);
        verify(conversationRepository).delete(conversation);
    }

    private static ConversationService service(ConversationRepository conversationRepository,
                                               ConversationMessageRepository messageRepository,
                                                AttachmentRepository attachmentRepository,
                                               EndpointRepository endpointRepository,
                                                ServerService serverService,
                                                OpenAiCompatibleClient client) {
        return new ConversationService(conversationRepository, messageRepository, attachmentRepository,
                endpointRepository, serverService, client, mock(EndpointService.class), mock(AttachmentService.class),
                new LlmProperties(), mock(MockxAgentTools.class), mock(AgentRunRepository.class), agentRunService(), mock(AgentRunOperationRepository.class), new PromptManager(), mock(MockPlanService.class));
    }

    private static ConversationService service(ConversationRepository conversationRepository,
                                                ConversationMessageRepository messageRepository,
                                                AttachmentRepository attachmentRepository,
                                                EndpointRepository endpointRepository,
                                                ServerService serverService,
                                                OpenAiCompatibleClient client,
                                                LlmProperties properties,
                                                MockxAgentTools agentTools) {
        return new ConversationService(conversationRepository, messageRepository, attachmentRepository,
                endpointRepository, serverService, client, mock(EndpointService.class), mock(AttachmentService.class),
                properties, agentTools, mock(AgentRunRepository.class), agentRunService(), mock(AgentRunOperationRepository.class), new PromptManager(), mock(MockPlanService.class));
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
            run.setStatus(AgentRunStatus.RUNNING);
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
        run.setStatus(AgentRunStatus.RUNNING);
        run.setMode(invocation.getArgument(1));
        run.setMockPlanId(invocation.getArgument(2));
        run.setCompletedOperations(0);
        return run;
    }

    private static ServerEntity httpServer() {
        ServerEntity server = new ServerEntity();
        server.setProtocol(Protocol.HTTP);
        return server;
    }

    private static ChatRequest chatRequest(String content) {
        return chatRequest(content, AgentMode.PLAN);
    }

    private static ChatRequest chatRequest(String content, AgentMode mode) {
        ChatRequest request = new ChatRequest();
        request.setContent(content);
        request.setMode(mode);
        return request;
    }

    private static ConversationMessageEntity conversationMessage(Long id, String role, String content) {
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
