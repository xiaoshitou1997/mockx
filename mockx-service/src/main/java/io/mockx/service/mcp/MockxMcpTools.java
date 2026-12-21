package io.mockx.service.mcp;

import io.mockx.common.error.Asserts;
import io.mockx.common.error.CommonErrorCodeEnum;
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
import io.mockx.service.request.scene.CreateSceneReq;
import io.mockx.service.request.scene.UpdateSceneReq;
import io.mockx.service.request.server.CreateServerReq;
import io.mockx.service.response.endpoint.PageEndpointItem;
import io.mockx.service.response.llm.ChatResp;
import io.mockx.service.response.llm.GetMockPlanResp;
import io.mockx.service.response.requestlog.PageRequestLogItem;
import io.mockx.service.response.server.CreateServerResp;
import io.mockx.service.response.server.PageServerItem;
import io.mockx.service.response.scene.PageSceneItem;
import io.mockx.service.service.ServerPageQuery;
import io.mockx.service.service.ConversationService;
import io.mockx.service.service.EndpointService;
import io.mockx.service.service.RequestLogService;
import io.mockx.service.service.SceneService;
import io.mockx.service.service.ServerService;
import io.mockx.service.service.SettingsService;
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
    private final SceneService sceneService;
    private final RequestLogService requestLogService;
    private final SettingsService settingsService;
    /** @Lazy 断真环：ConversationService→OpenAiChatModel→toolCallbackResolver→收集全部 ToolCallbackProvider→回本类。 */
    private final ConversationService conversationService;

    public MockxMcpTools(WorkspaceRepository workspaceRepository,
                         WorkspaceMemberRepository memberRepository,
                         ServerService serverService,
                         EndpointService endpointService,
                         SceneService sceneService,
                         RequestLogService requestLogService,
                         SettingsService settingsService,
                         @org.springframework.context.annotation.Lazy ConversationService conversationService) {
        this.workspaceRepository = workspaceRepository;
        this.memberRepository = memberRepository;
        this.serverService = serverService;
        this.endpointService = endpointService;
        this.sceneService = sceneService;
        this.requestLogService = requestLogService;
        this.settingsService = settingsService;
        this.conversationService = conversationService;
    }

    /**
     * 形态守卫（2026-12-21 裁决：两种工具形态都存在、全局配置二选一）。
     * tools/list 由 Spring AI 启动期展开无法动态裁剪，故形态约束落在调用口：DB 实时读，切换即刻生效，无需重启。
     * 细粒度 CRUD 属 fine_grained（通用 agent 自设计）；generate_mock 属 delegate（mockx 内置 agent 设计）。
     */
    private void requireSurface(String surface) {
        String current = settingsService.mcpToolSurface();
        if (!surface.equals(current)) {
            throw new IllegalStateException("MCP tool surface is currently '" + current
                    + "'; this tool requires '" + surface + "'. An admin can switch it in the admin console Settings page (mcp.tool_surface).");
        }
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

    // ── 工具面（13：服务 4 / 端点 2 / 场景 4 / 日志 1 / 生成 1 / 生命周期 2；领域闭环 create/list/update/delete 各实体齐备）──

    @Tool(name = "create_server", description = "创建 Mock 服务（指定协议与监听端口），返回 serverId 供后续工具链式使用。服务创建后为 STOPPED 状态，配置完成后必须调用 start_server 才会开始接流量")
    public Map<String, Object> createServer(
            @ToolParam(required = false, description = "工作区 id，缺省用你的默认工作区") Long workspaceId,
            @ToolParam(description = "服务名（≤128 字符）") String name,
            @ToolParam(description = "协议：HTTP/WEBSOCKET/COAP/SNMP/DIAMETER/SMPP/LDAP/RADIUS") String protocol,
            @ToolParam(description = "监听地址，通常 0.0.0.0") String host,
            @ToolParam(description = "监听端口（1-65535）") Integer port,
            @ToolParam(required = false, description = "描述（≤2000 字符）") String description) {
        requireSurface(SettingsService.SURFACE_FINE_GRAINED);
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
        requireSurface(SettingsService.SURFACE_FINE_GRAINED);
        resolveWorkspace(workspaceId);
        serverService.delete(serverId);
        return Map.of("deleted", true, "serverId", serverId);
    }

    @Tool(name = "add_endpoint", description = "给 Mock 服务添加端点并自动落一个默认场景（加完即可响应，返回 endpointId+sceneId）。"
            + "HTTP 服务用 path/method/statusCode/responseBody 快捷形态；"
            + "其他协议服务用 route/payload 直传协议原生字段（如 DIAMETER：route={\"command_code\":408,\"application_id\":5}，payload={\"Result-Code\":2001,\"avps\":{}}）；"
            + "两形态二选一，都传或都不传会报错。更多响应分支用 create_scene 追加")
    public Map<String, Object> addEndpoint(
            @ToolParam(required = false, description = "工作区 id，缺省用你的默认工作区") Long workspaceId,
            @ToolParam(description = "目标服务 id") Long serverId,
            @ToolParam(description = "端点名（≤128 字符）") String name,
            @ToolParam(required = false, description = "HTTP 形态：路径，如 /api/users") String path,
            @ToolParam(required = false, description = "HTTP 形态：方法 GET/POST/PUT/DELETE/PATCH") String method,
            @ToolParam(required = false, description = "HTTP 形态：期望响应状态码，如 200") Integer statusCode,
            @ToolParam(required = false, description = "HTTP 形态：响应体文本（JSON/任意文本）") String responseBody,
            @ToolParam(required = false, description = "非 HTTP 协议形态：协议原生路由字段，如 DIAMETER {\"command_code\":408,\"application_id\":5}") Map<String, Object> route,
            @ToolParam(required = false, description = "非 HTTP 协议形态：响应载荷，如 DIAMETER {\"Result-Code\":2001,\"avps\":{}}") Map<String, Object> payload) {
        requireSurface(SettingsService.SURFACE_FINE_GRAINED);
        resolveWorkspace(workspaceId);
        CreateEndpointReq request = new CreateEndpointReq();
        request.setName(name);
        boolean httpForm = path != null || method != null || statusCode != null;
        boolean nativeForm = route != null || payload != null;
        if (httpForm == nativeForm) {
            throw Asserts.fail(CommonErrorCodeEnum.COMMON_PARAM_INVALID);
        }
        Map<String, Object> defaultPayload;
        if (httpForm) {
            Asserts.notNull(path, CommonErrorCodeEnum.COMMON_PARAM_INVALID);
            Asserts.notNull(method, CommonErrorCodeEnum.COMMON_PARAM_INVALID);
            Asserts.notNull(statusCode, CommonErrorCodeEnum.COMMON_PARAM_INVALID);
            Map<String, Object> httpRoute = new LinkedHashMap<>();
            httpRoute.put("path", path);
            httpRoute.put("method", method.trim().toUpperCase());
            request.setRoute(httpRoute);
            Map<String, Object> responseSchema = new LinkedHashMap<>();
            responseSchema.put("status", statusCode);
            responseSchema.put("body", responseBody == null ? "" : responseBody);
            request.setResponseSchema(responseSchema);
            defaultPayload = new LinkedHashMap<>();
            defaultPayload.put("status_code", statusCode);
            defaultPayload.put("headers", Map.of("Content-Type", "application/json"));
            defaultPayload.put("body", responseBody == null ? "" : responseBody);
        } else {
            Asserts.notNull(route, CommonErrorCodeEnum.COMMON_PARAM_INVALID);
            Asserts.notNull(payload, CommonErrorCodeEnum.COMMON_PARAM_INVALID);
            request.setRoute(route);
            request.setResponseSchema(payload);
            defaultPayload = payload;
        }
        var resp = endpointService.create(serverId, request);
        // 快捷形态的响应承诺落为默认场景（空条件=回退），杜绝只建端点不建场景的 SCENE_MISS 空转
        CreateSceneReq scene = new CreateSceneReq();
        scene.setName(name + "-default");
        scene.setCondition(new LinkedHashMap<>());
        scene.setPriority(0);
        scene.setResponsePayload(defaultPayload);
        var sceneResp = sceneService.create(resp.getId(), scene);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("endpointId", resp.getId());
        out.put("serverId", serverId);
        out.put("sceneId", sceneResp.getId());
        out.put("route", request.getRoute());
        return out;
    }

    @Tool(name = "create_scene", description = "给端点追加一个响应分支场景，返回 sceneId。condition 空对象=默认回退场景"
            + "（每个端点恰好一个默认场景，add_endpoint 已自动建）；非默认场景按协议原生形态写匹配条件"
            + "（如 HTTP：{\"query_params\":{\"userId\":\"404-user\"}}；DIAMETER：{\"avps\":{\"User-Name\":\"unknown@realm\"}}），"
            + "response 为协议原生载荷（如 {\"status_code\":404,\"headers\":{},\"body\":{...}} 或 {\"Result-Code\":5030,\"avps\":{}}）")
    public Map<String, Object> createScene(
            @ToolParam(required = false, description = "工作区 id，缺省用你的默认工作区") Long workspaceId,
            @ToolParam(description = "目标端点 id") Long endpointId,
            @ToolParam(description = "场景名（≤128 字符，同一端点内不可重复）") String name,
            @ToolParam(description = "响应载荷：协议原生字段") Map<String, Object> response,
            @ToolParam(required = false, description = "匹配条件；空对象=默认回退场景") Map<String, Object> condition,
            @ToolParam(required = false, description = "匹配优先级，越大越先匹配，默认 0") Integer priority) {
        requireSurface(SettingsService.SURFACE_FINE_GRAINED);
        resolveWorkspace(workspaceId);
        CreateSceneReq request = new CreateSceneReq();
        request.setName(name);
        request.setResponsePayload(Asserts.notNull(response, CommonErrorCodeEnum.COMMON_PARAM_INVALID));
        request.setCondition(condition == null ? new LinkedHashMap<>() : condition);
        request.setPriority(priority == null ? 0 : priority);
        var resp = sceneService.create(endpointId, request);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("sceneId", resp.getId());
        out.put("endpointId", endpointId);
        out.put("isDefault", request.getCondition().isEmpty());
        return out;
    }

    @Tool(name = "update_scene", description = "修改场景（可改名称/条件/优先级/响应载荷，只传要改的字段）")
    public Map<String, Object> updateScene(
            @ToolParam(required = false, description = "工作区 id，缺省用你的默认工作区") Long workspaceId,
            @ToolParam(description = "场景 id") Long sceneId,
            @ToolParam(required = false, description = "新名称") String name,
            @ToolParam(required = false, description = "新条件；空对象=设为默认回退场景") Map<String, Object> condition,
            @ToolParam(required = false, description = "新优先级") Integer priority,
            @ToolParam(required = false, description = "新响应载荷：协议原生字段") Map<String, Object> response) {
        requireSurface(SettingsService.SURFACE_FINE_GRAINED);
        resolveWorkspace(workspaceId);
        UpdateSceneReq request = new UpdateSceneReq();
        request.setName(name);
        request.setCondition(condition);
        request.setPriority(priority);
        request.setResponsePayload(response);
        sceneService.update(sceneId, request);
        return Map.of("sceneId", sceneId, "updated", true);
    }

    @Tool(name = "delete_scene", description = "删除场景")
    public Map<String, Object> deleteScene(
            @ToolParam(required = false, description = "工作区 id，缺省用你的默认工作区") Long workspaceId,
            @ToolParam(description = "场景 id") Long sceneId) {
        requireSurface(SettingsService.SURFACE_FINE_GRAINED);
        resolveWorkspace(workspaceId);
        sceneService.delete(sceneId);
        return Map.of("deleted", true, "sceneId", sceneId);
    }

    @Tool(name = "list_scenes", description = "列出端点下的场景（id/名称/优先级/条件/响应载荷）。condition 为空对象的即默认回退场景，用于确认场景覆盖")
    public List<Map<String, Object>> listScenes(
            @ToolParam(required = false, description = "工作区 id，缺省用你的默认工作区") Long workspaceId,
            @ToolParam(description = "端点 id") Long endpointId) {
        resolveWorkspace(workspaceId);
        List<Map<String, Object>> out = new ArrayList<>();
        for (PageSceneItem item : sceneService.listByEndpoint(endpointId)) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("sceneId", item.getId());
            row.put("name", item.getName());
            row.put("priority", item.getPriority());
            row.put("isDefault", item.getCondition() == null || item.getCondition().isEmpty());
            row.put("condition", item.getCondition());
            row.put("response", item.getResponsePayload());
            out.add(row);
        }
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

    @Tool(name = "generate_mock", description = "AI 生成 Mock（10-60 秒）：按需求描述用平台内置 agent 设计端点与场景并自动落地，返回方案与落地结果。"
            + "不带 serverId 时自动新建 HTTP 服务（可用 protocol/name/port 指定，缺省自动分配端口），delegate 形态下推荐的一站式入口")
    public Map<String, Object> generateMock(
            @ToolParam(required = false, description = "工作区 id，缺省用你的默认工作区") Long workspaceId,
            @ToolParam(required = false, description = "目标服务 id（AI 方案落地到该服务）；缺省自动新建服务") Long serverId,
            @ToolParam(description = "需求描述，例如：端点 health，GET /health 返回 200 与 {\"ok\":true}") String requirement,
            @ToolParam(required = false, description = "自动建服务时的协议：HTTP/WEBSOCKET/COAP/SNMP/DIAMETER/SMPP/LDAP/RADIUS，缺省 HTTP") String protocol,
            @ToolParam(required = false, description = "自动建服务时的名称，缺省 mcp-delegate-<时间戳>") String name,
            @ToolParam(required = false, description = "自动建服务时的端口，缺省自动分配空闲端口") Integer port) {
        requireSurface(SettingsService.SURFACE_DELEGATE);
        resolveWorkspace(workspaceId);
        Long targetId = serverId;
        if (targetId == null) {
            CreateServerReq req = new CreateServerReq();
            req.setName(name == null || name.isBlank() ? "mcp-delegate-" + System.currentTimeMillis() : name.trim());
            req.setProtocol(protocol == null || protocol.isBlank()
                    ? ProtocolEnum.HTTP : ProtocolEnum.valueOf(protocol.trim().toUpperCase()));
            req.setHost("0.0.0.0");
            req.setPort(port == null ? serverService.findFreePort(null) : port);
            req.setTlsEnabled(false);
            var created = serverService.create(resolveWorkspace(workspaceId), req);
            targetId = created.getId();
        }
        CreateConversationReq createReq = new CreateConversationReq();
        createReq.setTitle("MCP 生成");
        var conv = conversationService.createConversation(targetId, null, createReq);
        ChatReq chatReq = new ChatReq();
        chatReq.setContent("请设计 Mock：" + requirement + "\n请提交方案。");
        chatReq.setMode(AgentModeEnum.PLAN);
        var chat = conversationService.chat(conv.getId(), chatReq);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("conversationId", conv.getId());
        out.put("serverId", targetId);
        if (serverId == null) {
            out.put("autoCreatedServer", true);
        }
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
        out.put("endpoints", listEndpoints(workspaceId, targetId));
        return out;
    }

    @Tool(name = "start_server", description = "启动 Mock 服务开始接流量（创建后为 STOPPED；COAP/SNMP 重启以应用快照配置变更）")
    public Map<String, Object> startServer(
            @ToolParam(required = false, description = "工作区 id，缺省用你的默认工作区") Long workspaceId,
            @ToolParam(description = "服务 id") Long serverId) {
        requireSurface(SettingsService.SURFACE_FINE_GRAINED);
        resolveWorkspace(workspaceId);
        serverService.start(serverId);
        return Map.of("started", true, "serverId", serverId);
    }

    @Tool(name = "stop_server", description = "停止 Mock 服务（停止接流量；快照协议 COAP/SNMP 的配置变更在下次启动生效）")
    public Map<String, Object> stopServer(
            @ToolParam(required = false, description = "工作区 id，缺省用你的默认工作区") Long workspaceId,
            @ToolParam(description = "服务 id") Long serverId) {
        requireSurface(SettingsService.SURFACE_FINE_GRAINED);
        resolveWorkspace(workspaceId);
        serverService.stop(serverId);
        return Map.of("stopped", true, "serverId", serverId);
    }
}
