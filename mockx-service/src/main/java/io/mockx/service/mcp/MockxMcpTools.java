package io.mockx.service.mcp;

import io.mockx.common.error.Asserts;
import io.mockx.service.entity.WorkspaceEntity;
import io.mockx.service.entity.enums.AgentModeEnum;
import io.mockx.service.entity.enums.ProtocolEnum;
import io.mockx.service.exception.WorkspaceErrorCodeEnum;
import io.mockx.service.repository.WorkspaceMemberRepository;
import io.mockx.service.repository.WorkspaceRepository;
import io.mockx.service.request.endpoint.CreateEndpointReq;
import io.mockx.service.request.llm.ChatReq;
import io.mockx.service.request.llm.CreateConversationReq;
import io.mockx.service.request.requestlog.PageRequestLogsReq;
import io.mockx.service.request.server.CreateServerReq;
import io.mockx.service.response.endpoint.PageEndpointItem;
import io.mockx.service.response.llm.ChatResp;
import io.mockx.service.response.llm.GetMockPlanResp;
import io.mockx.service.response.requestlog.PageRequestLogItem;
import io.mockx.service.response.server.CreateServerResp;
import io.mockx.service.response.server.PageServerItem;
import io.mockx.service.service.ServerPageQuery;
import io.mockx.service.service.ConversationService;
import io.mockx.service.service.EndpointService;
import io.mockx.service.service.RequestLogService;
import io.mockx.service.service.ServerService;
import io.mockx.service.service.security.UserPrincipal;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * MockX MCP 工具面（2026-12-19 立项，用户裁决：7 工具含 AI 生成 / 官方 starter Streamable HTTP / 工具参数可跨区）。
 * 形态：STREAMABLE HTTP（MCP 2025-06-18 发布规范，客户端兼容面最广）；注册走 @Tool+MethodToolCallbackProvider。MODERN 形态要求 per-message
 * Mcp-Method 头（超出已发布规范的草稿行为，现行真实客户端不发），故不采；注解扫描双栈桥接仍在。
 * 鉴权复用 X-API-Key 链——工具调用以
 * 密钥属主用户身份执行，Service 层守卫（工作区归属/写权限）原样生效；workspaceId 为可选参，
 * 缺省解析用户默认工作区（自有归属优先，其次首个成员区）。语义对齐业务 API：返回携带 id 供 agent 链式调用。
 */
@Service
public class MockxMcpTools {

    private final WorkspaceRepository workspaceRepository;
    private final WorkspaceMemberRepository memberRepository;
    private final ServerService serverService;
    private final EndpointService endpointService;
    private final RequestLogService requestLogService;
    /** @Lazy 断真环：ConversationService→OpenAiChatModel→toolCallbackResolver→收集全部 ToolCallbackProvider→回本类。 */
    private final ConversationService conversationService;

    public MockxMcpTools(WorkspaceRepository workspaceRepository,
                         WorkspaceMemberRepository memberRepository,
                         ServerService serverService,
                         EndpointService endpointService,
                         RequestLogService requestLogService,
                         @org.springframework.context.annotation.Lazy ConversationService conversationService) {
        this.workspaceRepository = workspaceRepository;
        this.memberRepository = memberRepository;
        this.serverService = serverService;
        this.endpointService = endpointService;
        this.requestLogService = requestLogService;
        this.conversationService = conversationService;
    }

    // ── 上下文解析 ──

    /** 密钥链已把属主用户写进 SecurityContext；此处兜底直取 principal。 */
    private Long currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UserPrincipal principal) {
            return principal.getUserId();
        }
        return null;
    }

    /** workspaceId 缺省解析：自有归属区取 id 最小者，否则首个成员区；都没有则明确报错。 */
    private Long resolveWorkspace(Long workspaceId) {
        if (workspaceId != null) {
            return workspaceId;
        }
        Long userId = currentUser();
        Asserts.notNull(userId, WorkspaceErrorCodeEnum.WORKSPACE_NOT_FOUND);
        List<WorkspaceEntity> owned = workspaceRepository.findByUserId(userId);
        if (owned != null && !owned.isEmpty()) {
            return owned.stream().min(Comparator.comparing(WorkspaceEntity::getId)).orElseThrow().getId();
        }
        List<io.mockx.service.entity.WorkspaceMemberEntity> memberships = memberRepository.findByUserId(userId);
        if (memberships != null && !memberships.isEmpty()) {
            return memberships.stream()
                    .map(io.mockx.service.entity.WorkspaceMemberEntity::getWorkspaceId)
                    .min(Long::compare).orElseThrow();
        }
        throw Asserts.fail(WorkspaceErrorCodeEnum.WORKSPACE_NOT_FOUND);
    }

    // ── 工具面（7）──

    @Tool(name = "create_server", description = "创建 Mock 服务（指定协议与监听端口），返回 serverId 供后续工具链式使用")
    public Map<String, Object> createServer(
            @ToolParam(required = false, description = "工作区 id，缺省用你的默认工作区") Long workspaceId,
            @ToolParam(description = "服务名（≤128 字符）") String name,
            @ToolParam(description = "协议：HTTP/WEBSOCKET/COAP/SNMP/DIAMETER/SMPP/LDAP/RADIUS") String protocol,
            @ToolParam(description = "监听地址，通常 0.0.0.0") String host,
            @ToolParam(description = "监听端口（1-65535）") Integer port,
            @ToolParam(required = false, description = "描述（≤2000 字符）") String description) {
        CreateServerReq request = new CreateServerReq();
        request.setName(name);
        request.setProtocol(ProtocolEnum.valueOf(protocol.trim().toUpperCase()));
        request.setHost(host);
        request.setPort(port);
        request.setDescription(description);
        request.setTlsEnabled(false);
        var resp = serverService.create(resolveWorkspace(workspaceId), request);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("serverId", resp.getId());
        out.put("name", name);
        out.put("protocol", protocol.trim().toUpperCase());
        out.put("port", port);
        return out;
    }

    @Tool(name = "list_servers", description = "列出工作区内的 Mock 服务（id/名称/协议/端口/状态），用于选择操作目标")
    public List<Map<String, Object>> listServers(
            @ToolParam(required = false, description = "工作区 id，缺省用你的默认工作区") Long workspaceId,
            @ToolParam(required = false, description = "名称关键词过滤") String keyword) {
        var page = serverService.page(new ServerPageQuery(
                resolveWorkspace(workspaceId), 1, 20, null, null, null, null, keyword));
        List<Map<String, Object>> out = new ArrayList<>();
        for (PageServerItem item : page.getItems()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("serverId", item.getId());
            row.put("name", item.getName());
            row.put("protocol", String.valueOf(item.getProtocol()));
            row.put("port", item.getPort());
            row.put("status", String.valueOf(item.getStatus()));
            out.add(row);
        }
        return out;
    }

    @Tool(name = "delete_server", description = "删除 Mock 服务（级联删除其端点/场景/请求记录，不可恢复）")
    public Map<String, Object> deleteServer(
            @ToolParam(required = false, description = "工作区 id，缺省用你的默认工作区") Long workspaceId,
            @ToolParam(description = "要删除的服务 id") Long serverId) {
        resolveWorkspace(workspaceId);
        serverService.delete(serverId);
        return Map.of("deleted", true, "serverId", serverId);
    }

    @Tool(name = "add_endpoint", description = "给 HTTP Mock 服务添加端点（路由+期望响应），返回 endpointId")
    public Map<String, Object> addEndpoint(
            @ToolParam(required = false, description = "工作区 id，缺省用你的默认工作区") Long workspaceId,
            @ToolParam(description = "目标服务 id") Long serverId,
            @ToolParam(description = "端点名（≤128 字符）") String name,
            @ToolParam(description = "HTTP 路径，如 /api/users") String path,
            @ToolParam(description = "HTTP 方法：GET/POST/PUT/DELETE/PATCH") String method,
            @ToolParam(description = "期望响应状态码，如 200") Integer statusCode,
            @ToolParam(required = false, description = "响应体文本（JSON/任意文本）") String responseBody) {
        resolveWorkspace(workspaceId);
        CreateEndpointReq request = new CreateEndpointReq();
        request.setName(name);
        Map<String, Object> route = new LinkedHashMap<>();
        route.put("path", path);
        route.put("method", method.trim().toUpperCase());
        request.setRoute(route);
        Map<String, Object> responseSchema = new LinkedHashMap<>();
        responseSchema.put("status", statusCode);
        responseSchema.put("body", responseBody == null ? "" : responseBody);
        request.setResponseSchema(responseSchema);
        var resp = endpointService.create(serverId, request);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("endpointId", resp.getId());
        out.put("serverId", serverId);
        out.put("path", path);
        out.put("method", method.trim().toUpperCase());
        return out;
    }

    @Tool(name = "list_endpoints", description = "列出服务下的端点（id/名称/路由），用于确认配置")
    public List<Map<String, Object>> listEndpoints(
            @ToolParam(required = false, description = "工作区 id，缺省用你的默认工作区") Long workspaceId,
            @ToolParam(description = "服务 id") Long serverId) {
        resolveWorkspace(workspaceId);
        var page = endpointService.pageByServer(serverId, 1, 50);
        List<Map<String, Object>> out = new ArrayList<>();
        for (PageEndpointItem item : page.getItems()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("endpointId", item.getId());
            row.put("name", item.getName());
            row.put("route", item.getRoute());
            out.add(row);
        }
        return out;
    }

    @Tool(name = "query_request_logs", description = "查询 Mock 服务的请求日志（含匹配结果），用于验证 mock 行为")
    public List<Map<String, Object>> queryRequestLogs(
            @ToolParam(required = false, description = "工作区 id，缺省用你的默认工作区") Long workspaceId,
            @ToolParam(required = false, description = "只看某服务") Long serverId,
            @ToolParam(required = false, description = "关键词过滤") String keyword,
            @ToolParam(required = false, description = "页码，缺省 1") Integer pageNumber) {
        PageRequestLogsReq request = new PageRequestLogsReq();
        if (serverId != null) {
            request.setServerId(serverId);
        }
        if (keyword != null) {
            request.setKeyword(keyword);
        }
        request.setPageNumber(pageNumber == null ? 1 : pageNumber);
        request.setPageSize(20);
        var page = requestLogService.page(resolveWorkspace(workspaceId), request);
        List<Map<String, Object>> out = new ArrayList<>();
        for (var item : page.getItems()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("logId", item.getId());
            row.put("serverId", item.getServerId());
            row.put("protocol", String.valueOf(item.getProtocol()));
            row.put("status", String.valueOf(item.getStatus()));
            row.put("createdAt", String.valueOf(item.getCreatedAt()));
            out.add(row);
        }
        return out;
    }

    @Tool(name = "generate_mock", description = "AI 生成 Mock（10-60 秒）：按需求描述用平台 AI 设计端点与场景并自动落地到服务，返回方案与落地结果")
    public Map<String, Object> generateMock(
            @ToolParam(required = false, description = "工作区 id，缺省用你的默认工作区") Long workspaceId,
            @ToolParam(description = "目标服务 id（AI 方案落地到该服务）") Long serverId,
            @ToolParam(description = "需求描述，例如：端点 health，GET /health 返回 200 与 {\"ok\":true}") String requirement) {
        resolveWorkspace(workspaceId);
        CreateConversationReq createReq = new CreateConversationReq();
        createReq.setTitle("MCP 生成");
        var conv = conversationService.createConversation(serverId, null, createReq);
        ChatReq chatReq = new ChatReq();
        chatReq.setContent("请设计 Mock：" + requirement + "\n请提交方案。");
        chatReq.setMode(AgentModeEnum.PLAN);
        var chat = conversationService.chat(conv.getId(), chatReq);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("conversationId", conv.getId());
        var plan = conversationService.findLatestMockPlan(conv.getId());
        if (plan == null) {
            out.put("planStatus", "NONE");
            out.put("reply", chat.getContent());
            return out;
        }
        out.put("planId", plan.getId());
        if (plan.getStatus() != null && !"APPLIED".equals(plan.getStatus())) {
            conversationService.validateMockPlan(conv.getId(), plan.getId());
            conversationService.executeMockPlan(conv.getId(), plan.getId());
            plan = conversationService.findLatestMockPlan(conv.getId());
        }
        out.put("planStatus", plan.getStatus());
        out.put("endpoints", listEndpoints(workspaceId, serverId));
        return out;
    }
}
