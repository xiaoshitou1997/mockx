package io.mockx.service.controller;

import io.mockx.service.response.llm.ListMessageResponse;
import io.mockx.service.response.llm.ListConversationResponse;
import io.mockx.service.response.llm.ListUserConversationResponse;
import io.mockx.common.web.Result;
import io.mockx.common.web.Page;
import io.mockx.service.response.llm.ArchiveConversationResponse;
import io.mockx.service.request.llm.ChatRequest;
import io.mockx.service.response.llm.ContinueChatResponse;
import io.mockx.service.response.llm.CreateConversationResponse;
import io.mockx.service.response.llm.ExecuteMockPlanResponse;
import io.mockx.service.response.llm.GetUserConversationResponse;
import io.mockx.service.response.llm.ListConversationResponseItem;
import io.mockx.service.request.llm.ListServerConversationsRequest;
import io.mockx.service.request.llm.CreateConversationRequest;
import io.mockx.service.response.llm.GetAgentRunResponse;
import io.mockx.service.response.llm.GetMockPlanResponse;
import io.mockx.service.request.llm.ListUserConversationsRequest;
import io.mockx.service.response.llm.ListUserConversationResponseItem;
import io.mockx.service.response.llm.RenameConversationResponse;
import io.mockx.service.response.llm.RestoreConversationResponse;
import io.mockx.service.request.llm.UpdateConversationRequest;
import io.mockx.service.enums.AgentModeEnum;
import io.mockx.service.service.ChatWithAttachmentsRequest;
import io.mockx.service.service.ConversationService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.Valid;
import java.util.List;
import io.mockx.service.response.llm.ChatResponse;


@RestController
@Validated
public class ConversationController {
    private final ConversationService conversationService;

    public ConversationController(ConversationService conversationService) {
        this.conversationService = conversationService;
    }

    @Operation(summary = "在服务下新建对话")
    @PostMapping("/api/servers/{serverId}/conversations")
    @PreAuthorize("hasAuthority('conversation:list:create')")
    public Result<CreateConversationResponse> createServerConversation(@PathVariable Long serverId, @Valid @RequestBody CreateConversationRequest request) {
        return Result.success(conversationService.createConversation(serverId, null, request));
    }

    @Operation(summary = "在接口下新建对话")
    @PostMapping("/api/endpoints/{endpointId}/conversations")
    @PreAuthorize("hasAuthority('conversation:list:create')")
    public Result<CreateConversationResponse> createEndpointConversation(@PathVariable Long endpointId, @Valid @RequestBody CreateConversationRequest request) {
        return Result.success(conversationService.createConversation(null, endpointId, request));
    }

    @Operation(summary = "查询当前用户的全部对话列表")
    @GetMapping("/api/conversations")
    @PreAuthorize("hasAuthority('conversation:list')")
    public Result<ListUserConversationResponse> listUserConversations() {
        return Result.success(conversationService.listUserConversations());
    }

    @Operation(summary = "分页查询当前用户的对话列表")
    @GetMapping("/api/conversations/page")
    @PreAuthorize("hasAuthority('conversation:list')")
    public Result<Page<ListUserConversationResponseItem>> pageUserConversations(
            @Valid @ModelAttribute ListUserConversationsRequest request) {
        return Result.success(conversationService.pageUserConversations(request.getPage(), request.getSize(), request.getKeyword(), request.getStatus()));
    }

    @Operation(summary = "查询单个对话详情")
    @GetMapping("/api/conversations/{id}")
    @PreAuthorize("hasAuthority('conversation:list')")
    public Result<GetUserConversationResponse> getUserConversation(@PathVariable Long id) {
        return Result.success(conversationService.getUserConversation(id));
    }

    @Operation(summary = "重命名对话")
    @PutMapping("/api/conversations/{id}")
    @PreAuthorize("hasAuthority('conversation:list:rename')")
    public Result<RenameConversationResponse> rename(@PathVariable Long id,
                                             @Valid @RequestBody UpdateConversationRequest request) {
        return Result.success(conversationService.rename(id, request));
    }

    @Operation(summary = "归档对话")
    @PostMapping("/api/conversations/{id}/archive")
    @PreAuthorize("hasAuthority('conversation:list:archive')")
    public Result<ArchiveConversationResponse> archive(@PathVariable Long id) {
        return Result.success(conversationService.archive(id));
    }

    @Operation(summary = "恢复已归档的对话")
    @PostMapping("/api/conversations/{id}/restore")
    @PreAuthorize("hasAuthority('conversation:list:restore')")
    public Result<RestoreConversationResponse> restore(@PathVariable Long id) {
        return Result.success(conversationService.restore(id));
    }

    @Operation(summary = "删除对话")
    @DeleteMapping("/api/conversations/{id}")
    @PreAuthorize("hasAuthority('conversation:list:delete')")
    public Result<Void> delete(@PathVariable Long id) {
        conversationService.delete(id);
        return Result.success();
    }

    @Operation(summary = "查询服务下的对话列表")
    @GetMapping("/api/servers/{serverId}/conversations")
    @PreAuthorize("hasAuthority('conversation:list')")
    public Result<ListConversationResponse> listConversations(@PathVariable Long serverId) {
        return Result.success(conversationService.listConversations(serverId));
    }

    @Operation(summary = "分页查询服务下的对话列表")
    @GetMapping("/api/servers/{serverId}/conversations/page")
    @PreAuthorize("hasAuthority('conversation:list')")
    public Result<Page<ListConversationResponseItem>> pageConversations(@PathVariable Long serverId,
                                                       @Valid @ModelAttribute ListServerConversationsRequest request) {
        return Result.success(conversationService.pageConversations(serverId, request.getPage(), request.getSize()));
    }

    @Operation(summary = "查询对话的消息列表")
    @GetMapping("/api/conversations/{id}/messages")
    @PreAuthorize("hasAuthority('conversation:list')")
    public Result<ListMessageResponse> listMessages(@PathVariable Long id) {
        return Result.success(conversationService.listMessages(id));
    }

    @Operation(summary = "查询对话最近一次 Agent 运行")
    @GetMapping("/api/conversations/{id}/agent-runs/latest")
    @PreAuthorize("hasAuthority('conversation:list')")
    public Result<GetAgentRunResponse> getLatestAgentRun(@PathVariable Long id) {
        return Result.success(conversationService.findLatestAgentRun(id));
    }

    @Operation(summary = "查询对话最近一次 Mock 方案")
    @GetMapping("/api/conversations/{id}/mock-plans/latest")
    @PreAuthorize("hasAuthority('conversation:list')")
    public Result<GetMockPlanResponse> findLatestMockPlan(@PathVariable Long id) {
        return Result.success(conversationService.findLatestMockPlan(id));
    }

    @Operation(summary = "执行 Mock 方案落地为服务端配置")
    @PostMapping("/api/conversations/{id}/mock-plans/{planId}/execute")
    @PreAuthorize("hasAuthority('conversation:list:manage_plan')")
    public Result<ExecuteMockPlanResponse> executeMockPlan(@PathVariable Long id, @PathVariable Long planId) {
        return Result.success(conversationService.executeMockPlan(id, planId));
    }

    @Operation(summary = "校验 Mock 方案的场景是否符合预期")
    @PostMapping("/api/conversations/{id}/mock-plans/{planId}/validate")
    @PreAuthorize("hasAuthority('conversation:list:manage_plan')")
    public Result<GetMockPlanResponse> validateMockPlan(@PathVariable Long id, @PathVariable Long planId) {
        return Result.success(conversationService.validateMockPlan(id, planId));
    }

    @Operation(summary = "取消进行中的 Agent 运行")
    @PostMapping("/api/conversations/{id}/agent-runs/{runId}/cancel")
    @PreAuthorize("hasAuthority('conversation:list:manage_plan')")
    public Result<Void> cancelAgentRun(@PathVariable Long id, @PathVariable Long runId) {
        conversationService.cancelAgentRun(id, runId);
        return Result.success();
    }

    @Operation(summary = "发送对话消息（纯文本）")
    @PostMapping("/api/conversations/{id}/messages")
    @PreAuthorize("hasAuthority('conversation:list:chat')")
    public Result<ChatResponse> chat(@PathVariable Long id, @Valid @RequestBody ChatRequest request) {
        return Result.success(conversationService.chat(id, request));
    }

    @Operation(summary = "继续上一轮中断的 Agent 运行")
    @PostMapping("/api/conversations/{id}/continue")
    @PreAuthorize("hasAuthority('conversation:list:chat')")
    public Result<ContinueChatResponse> continueChat(@PathVariable Long id) {
        return Result.success(conversationService.continueChat(id));
    }

    @Operation(summary = "发送对话消息并携带附件")
    @PostMapping(value = "/api/conversations/{id}/messages", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('conversation:list:chat')")
    public Result<ChatResponse> chatWithAttachments(@PathVariable Long id,
                                            @RequestPart(value = "content", required = false) String content,
                                            @RequestParam(required = false) AgentModeEnum mode,
                                            @RequestPart(value = "files", required = false) List<MultipartFile> files) {
        return Result.success(conversationService.chatWithAttachments(
                new ChatWithAttachmentsRequest(id, content, files, mode == null ? AgentModeEnum.PLAN : mode)));
    }

}
