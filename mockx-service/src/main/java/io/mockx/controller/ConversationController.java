package io.mockx.controller;

import io.mockx.common.web.ApiResponse;
import io.mockx.enums.Permission;
import io.mockx.security.RequirePermission;
import io.mockx.common.web.Page;
import io.mockx.dto.llm.ChatRequest;
import io.mockx.dto.llm.ConversationView;
import io.mockx.dto.llm.CreateConversationRequest;
import io.mockx.dto.llm.AgentRunView;
import io.mockx.dto.llm.MockPlanView;
import io.mockx.dto.llm.MessageView;
import io.mockx.dto.llm.UserConversationView;
import io.mockx.dto.llm.UpdateConversationRequest;
import io.mockx.enums.ConversationStatus;
import io.mockx.enums.AgentMode;
import io.mockx.service.ConversationService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;

import jakarta.validation.Valid;
import java.util.List;

@RestController
public class ConversationController {
    private final ConversationService service;

    public ConversationController(ConversationService service) {
        this.service = service;
    }

    @PostMapping("/api/servers/{serverId}/conversations")
    @RequirePermission(Permission.CONVERSATION_CREATE)
    public ApiResponse<ConversationView> createServerConversation(@PathVariable Long serverId, @Valid @RequestBody CreateConversationRequest request) {
        return ApiResponse.ok(service.createConversation(serverId, null, request));
    }

    @PostMapping("/api/endpoints/{endpointId}/conversations")
    @RequirePermission(Permission.CONVERSATION_CREATE)
    public ApiResponse<ConversationView> createEndpointConversation(@PathVariable Long endpointId, @Valid @RequestBody CreateConversationRequest request) {
        return ApiResponse.ok(service.createConversation(null, endpointId, request));
    }

    @GetMapping("/api/conversations")
    @RequirePermission(Permission.CONVERSATION_VIEW)
    public ApiResponse<Page<UserConversationView>> listUserConversations() {
        // 子资源全量列表包固定分页结构（rows 全量、total=rows.size()，规模受业务约束，分页豁免见 HLD）
        var rows = service.listUserConversations();
        return ApiResponse.ok(new Page<>(rows, rows.size()));
    }

    @GetMapping("/api/conversations/page")
    @RequirePermission(Permission.CONVERSATION_VIEW)
    public ApiResponse<Page<UserConversationView>> pageUserConversations(
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) ConversationStatus status) {
        return ApiResponse.ok(service.pageUserConversations(page, size, keyword, status));
    }

    @GetMapping("/api/conversations/{id}")
    @RequirePermission(Permission.CONVERSATION_VIEW)
    public ApiResponse<UserConversationView> getUserConversation(@PathVariable Long id) {
        return ApiResponse.ok(service.getUserConversation(id));
    }

    @PutMapping("/api/conversations/{id}")
    @RequirePermission(Permission.CONVERSATION_CREATE)
    public ApiResponse<UserConversationView> rename(@PathVariable Long id,
                                                     @Valid @RequestBody UpdateConversationRequest request) {
        return ApiResponse.ok(service.rename(id, request));
    }

    @PostMapping("/api/conversations/{id}/archive")
    @RequirePermission(Permission.CONVERSATION_CREATE)
    public ApiResponse<UserConversationView> archive(@PathVariable Long id) {
        return ApiResponse.ok(service.archive(id));
    }

    @PostMapping("/api/conversations/{id}/restore")
    @RequirePermission(Permission.CONVERSATION_CREATE)
    public ApiResponse<UserConversationView> restore(@PathVariable Long id) {
        return ApiResponse.ok(service.restore(id));
    }

    @DeleteMapping("/api/conversations/{id}")
    @RequirePermission(Permission.CONVERSATION_CREATE)
    public ApiResponse<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ApiResponse.ok();
    }

    @GetMapping("/api/servers/{serverId}/conversations")
    @RequirePermission(Permission.CONVERSATION_VIEW)
    public ApiResponse<Page<ConversationView>> listConversations(@PathVariable Long serverId) {
        // 子资源全量列表包固定分页结构（rows 全量、total=rows.size()，规模受业务约束，分页豁免见 HLD）
        var rows = service.listConversations(serverId);
        return ApiResponse.ok(new Page<>(rows, rows.size()));
    }

    @GetMapping("/api/servers/{serverId}/conversations/page")
    @RequirePermission(Permission.CONVERSATION_VIEW)
    public ApiResponse<Page<ConversationView>> pageConversations(@PathVariable Long serverId,
                                                                       @RequestParam(defaultValue = "1") long page,
                                                                       @RequestParam(defaultValue = "10") long size) {
        return ApiResponse.ok(service.pageConversations(serverId, page, size));
    }

    @GetMapping("/api/conversations/{id}/messages")
    @RequirePermission(Permission.CONVERSATION_VIEW)
    public ApiResponse<Page<MessageView>> listMessages(@PathVariable Long id) {
        // 子资源全量列表包固定分页结构（rows 全量、total=rows.size()，规模受业务约束，分页豁免见 HLD）
        var rows = service.listMessages(id);
        return ApiResponse.ok(new Page<>(rows, rows.size()));
    }

    @GetMapping("/api/conversations/{id}/agent-runs/latest")
    @RequirePermission(Permission.CONVERSATION_VIEW)
    public ApiResponse<AgentRunView> latestAgentRun(@PathVariable Long id) {
        return ApiResponse.ok(service.latestAgentRun(id));
    }

    @GetMapping("/api/conversations/{id}/mock-plans/latest")
    @RequirePermission(Permission.CONVERSATION_VIEW)
    public ApiResponse<MockPlanView> latestMockPlan(@PathVariable Long id) {
        return ApiResponse.ok(service.latestMockPlan(id));
    }

    @PostMapping("/api/conversations/{id}/mock-plans/{planId}/execute")
    @RequirePermission(Permission.CONVERSATION_CREATE)
    public ApiResponse<MessageView> executeMockPlan(@PathVariable Long id, @PathVariable Long planId) {
        return ApiResponse.ok(service.executeMockPlan(id, planId));
    }

    @PostMapping("/api/conversations/{id}/mock-plans/{planId}/validate")
    @RequirePermission(Permission.CONVERSATION_CREATE)
    public ApiResponse<MockPlanView> validateMockPlan(@PathVariable Long id, @PathVariable Long planId) {
        return ApiResponse.ok(service.validateMockPlan(id, planId));
    }

    @PostMapping("/api/conversations/{id}/agent-runs/{runId}/cancel")
    @RequirePermission(Permission.CONVERSATION_CREATE)
    public ApiResponse<Void> cancelAgentRun(@PathVariable Long id, @PathVariable Long runId) {
        service.cancelAgentRun(id, runId);
        return ApiResponse.ok();
    }

    @PostMapping("/api/conversations/{id}/messages")
    @RequirePermission(Permission.CONVERSATION_CREATE)
    public ApiResponse<MessageView> chat(@PathVariable Long id, @Valid @RequestBody ChatRequest request) {
        return ApiResponse.ok(service.chat(id, request));
    }

    @PostMapping("/api/conversations/{id}/continue")
    @RequirePermission(Permission.CONVERSATION_CREATE)
    public ApiResponse<MessageView> continueChat(@PathVariable Long id) {
        return ApiResponse.ok(service.continueChat(id));
    }

    @PostMapping(value = "/api/conversations/{id}/messages", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @RequirePermission(Permission.CONVERSATION_CREATE)
    public ApiResponse<MessageView> chatWithAttachments(@PathVariable Long id,
                                                        @RequestPart(value = "content", required = false) String content,
                                                        @RequestParam(required = false) AgentMode mode,
                                                        @RequestPart(value = "files", required = false) List<MultipartFile> files) {
        return ApiResponse.ok(service.chatWithAttachments(id, content, files, mode == null ? AgentMode.PLAN : mode));
    }

}
