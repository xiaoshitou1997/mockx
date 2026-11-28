package io.mockx.service;

import io.mockx.exception.MockxErrorCodeEnum;

import io.mockx.common.error.ServiceException;

import io.mockx.dto.endpoint.CreateEndpointRequest;
import io.mockx.dto.endpoint.EndpointView;
import io.mockx.dto.endpoint.UpdateEndpointRequest;
import io.mockx.dto.llm.OpenAiToolDefinition;
import io.mockx.dto.llm.AgentEndpointResult;
import io.mockx.dto.llm.AgentSceneResult;
import io.mockx.dto.llm.ToolExecutionResult;
import io.mockx.dto.scene.CreateSceneRequest;
import io.mockx.dto.scene.SceneView;
import io.mockx.dto.scene.UpdateSceneRequest;
import io.mockx.entity.EndpointEntity;
import io.mockx.entity.SceneEntity;
import io.mockx.entity.ServerEntity;
import io.mockx.enums.ResponseMode;
import io.mockx.dto.llm.ServerInfoView;
import io.mockx.dto.llm.EndpointInfoView;
import io.mockx.dto.llm.SceneInfoView;
import io.mockx.util.JsonUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import io.mockx.enums.AgentMode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class MockxAgentTools {
    public static final String SUBMIT_MOCK_PLAN = "submit_mock_plan";

    private final ServerService serverService;
    private final EndpointService endpointService;
    private final SceneService sceneService;
    private final org.springframework.context.MessageSource messageSource;

    /** Compat ctor: delegates with a null MessageSource (used by tests/manual wiring). */
    public MockxAgentTools(ServerService serverService, EndpointService endpointService, SceneService sceneService) {
        this(null, serverService, endpointService, sceneService);
    }

    @Autowired
    public MockxAgentTools(org.springframework.context.MessageSource messageSource,
                           ServerService serverService, EndpointService endpointService, SceneService sceneService) {
        this.messageSource = messageSource;
        this.serverService = serverService;
        this.endpointService = endpointService;
        this.sceneService = sceneService;
    }

    public List<OpenAiToolDefinition> toolDefinitions(AgentMode mode, boolean endpointScoped) {
        List<OpenAiToolDefinition> tools = new ArrayList<>();
        tools.add(OpenAiToolDefinition.function("get_server_info",
                "获取当前 Server 的信息，包括所有 Endpoint 和 Scene 配置",
                params(req("server_id", "integer", "Server ID"))));
        if (mode == AgentMode.PLAN) {
            tools.add(OpenAiToolDefinition.function(SUBMIT_MOCK_PLAN,
                    "提交协议原生 Mock 方案草案供用户审阅。方案不会修改任何 Endpoint 或 Scene。",
                    params(req("plan", "object",
                            "完整 Mock 方案。结构：{endpoints:[{name, route:{...协议路由字段}, scenes:[{name, "
                                    + "priority, condition(必须为 JSON 对象，不可为数组), response:{...}, "
                                    + "requestExample(对象), expectedStatus(整数), expectedBodyFields(必须为 "
                                    + "JSON 对象，键为响应字段名，值为示例值，不可为数组)}]}]}。"
                                    + "所有 Map 类型字段必须是对象字面量而非数组。"))));
        } else if (!endpointScoped) {
            tools.add(OpenAiToolDefinition.function("create_endpoint", "创建 Endpoint",
                    params(req("server_id", "integer", "Server ID"), req("name", "string", "Endpoint 名称"),
                            req("route", "object", "协议原生路由字段"))));
            tools.add(OpenAiToolDefinition.function("update_endpoint", "更新 Endpoint",
                    params(req("endpoint_id", "integer", "Endpoint ID"), opt("name", "string", "Endpoint 名称"),
                            opt("route", "object", "协议原生路由字段"))));
            tools.add(OpenAiToolDefinition.function("delete_endpoint", "删除 Endpoint",
                    params(req("endpoint_id", "integer", "Endpoint ID"))));
            tools.add(OpenAiToolDefinition.function("create_scene", "创建 Scene",
                    params(req("endpoint_id", "integer", "Endpoint ID"), req("name", "string", "Scene 名称"),
                            req("response", "object", "响应内容"), opt("condition", "object", "匹配条件"),
                            opt("priority", "integer", "优先级"))));
            tools.add(OpenAiToolDefinition.function("update_scene", "更新 Scene",
                    params(req("scene_id", "integer", "Scene ID"), opt("name", "string", "Scene 名称"),
                            opt("response", "object", "响应内容"), opt("condition", "object", "匹配条件"),
                            opt("priority", "integer", "优先级"))));
            tools.add(OpenAiToolDefinition.function("delete_scene", "删除 Scene",
                    params(req("scene_id", "integer", "Scene ID"))));
        }
        if (mode == AgentMode.BUILD && endpointScoped) {
            tools.add(OpenAiToolDefinition.function("create_scene", "创建 Scene",
                    params(req("endpoint_id", "integer", "Endpoint ID"), req("name", "string", "Scene 名称"),
                            req("response", "object", "响应内容"), opt("condition", "object", "匹配条件"),
                            opt("priority", "integer", "优先级"))));
            tools.add(OpenAiToolDefinition.function("update_scene", "更新 Scene",
                    params(req("scene_id", "integer", "Scene ID"), opt("name", "string", "Scene 名称"),
                            opt("response", "object", "响应内容"), opt("condition", "object", "匹配条件"),
                            opt("priority", "integer", "优先级"))));
            tools.add(OpenAiToolDefinition.function("delete_scene", "删除 Scene",
                    params(req("scene_id", "integer", "Scene ID"))));
        }
        return tools;
    }

    @SuppressWarnings("unchecked")
    public String execute(String functionName, Map<String, Object> args, Long serverId, Long scopedEndpointId) {
        try {
            validateScope(functionName, args, serverId, scopedEndpointId);
            ToolExecutionResult result;
            switch (functionName) {
                case "get_server_info":
                    result = ToolExecutionResult.ok(getServerInfo(asLong(args.get("server_id"))));
                    break;
                case "create_endpoint":
                    result = ToolExecutionResult.ok(endpointResult(createEndpoint(args)));
                    break;
                case "update_endpoint":
                    result = ToolExecutionResult.ok(endpointResult(updateEndpoint(args)));
                    break;
                case "delete_endpoint":
                    result = ToolExecutionResult.ok(deleteEndpoint(asLong(args.get("endpoint_id"))));
                    break;
                case "create_scene":
                    result = ToolExecutionResult.ok(sceneResult(createScene(args)));
                    break;
                case "update_scene":
                    result = ToolExecutionResult.ok(sceneResult(updateScene(args)));
                    break;
                case "delete_scene":
                    result = ToolExecutionResult.ok(deleteScene(asLong(args.get("scene_id"))));
                    break;
                default:
                    result = ToolExecutionResult.fail("未知工具: " + functionName);
            }
            return JsonUtils.write(result);
        } catch (Exception e) {
            String message = e instanceof ServiceException
                    ? ((ServiceException) e).getErrorCode().code() : e.getMessage();
            return JsonUtils.write(ToolExecutionResult.fail(message));
        }
    }

    private void validateScope(String functionName, Map<String, Object> args, Long serverId, Long scopedEndpointId) {
        if ("get_server_info".equals(functionName) || "create_endpoint".equals(functionName)) {
            if (asLong(args.get("server_id")) != serverId) throw new ServiceException(MockxErrorCodeEnum.SERVER_FORBIDDEN);
            return;
        }
        if (functionName.endsWith("endpoint")) {
            EndpointEntity endpoint = endpointService.getOrThrow(asLong(args.get("endpoint_id")));
            requireEndpointScope(endpoint, serverId, scopedEndpointId);
            return;
        }
        if (functionName.endsWith("scene")) {
            long endpointId = "create_scene".equals(functionName) ? asLong(args.get("endpoint_id"))
                    : sceneService.getOrThrow(asLong(args.get("scene_id"))).getEndpointId();
            requireEndpointScope(endpointService.getOrThrow(endpointId), serverId, scopedEndpointId);
        }
    }

    private void requireEndpointScope(EndpointEntity endpoint, Long serverId, Long scopedEndpointId) {
        if (!serverId.equals(endpoint.getServerId()) || (scopedEndpointId != null && !scopedEndpointId.equals(endpoint.getId()))) {
            throw new ServiceException(MockxErrorCodeEnum.ENDPOINT_FORBIDDEN);
        }
    }

    private ServerInfoView getServerInfo(long serverId) {
        ServerEntity server = serverService.getOrThrow(serverId);
        List<EndpointInfoView> epList = new ArrayList<>();
        for (EndpointView ep : endpointService.listByServer(serverId)) {
            List<SceneInfoView> scList = new ArrayList<>();
            for (SceneView sc : sceneService.listByEndpoint(ep.getId())) {
                scList.add(new SceneInfoView(sc.getId(), sc.getName(), sc.getPriority(),
                        sc.getCondition(), sc.getResponsePayload()));
            }
            epList.add(new EndpointInfoView(ep.getId(), ep.getName(), ep.getRoute(), scList));
        }
        return new ServerInfoView(
                server.getId(), server.getName(), server.getProtocol().name(),
                server.getPort(), server.getStatus().name(), epList);
    }

    @SuppressWarnings("unchecked")
    private EndpointView createEndpoint(Map<String, Object> args) {
        long serverId = asLong(args.get("server_id"));
        Map<String, Object> route = args.containsKey("route")
                ? new LinkedHashMap<>((Map<String, Object>) args.get("route")) : new LinkedHashMap<>();
        if (route.isEmpty()) {
            route.put("method", args.getOrDefault("method", "GET"));
            route.put("path", args.getOrDefault("path", "/"));
        }
        for (EndpointView endpoint : endpointService.listByServer(serverId)) {
            if (route.equals(endpoint.getRoute())) {
                return endpoint;
            }
        }
        CreateEndpointRequest req = new CreateEndpointRequest(
                (String) args.get("name"), route,
                (Map<String, Object>) args.get("request_schema"),
                (Map<String, Object>) args.get("response_schema"),
                ResponseMode.SCENE, null, null);
        return endpointService.create(serverId, req);
    }

    @SuppressWarnings("unchecked")
    private EndpointView updateEndpoint(Map<String, Object> args) {
        long endpointId = asLong(args.get("endpoint_id"));
        EndpointEntity existing = endpointService.getOrThrow(endpointId);
        Map<String, Object> route = new LinkedHashMap<>(existing.getRoute());
        if (args.containsKey("route")) route = new LinkedHashMap<>((Map<String, Object>) args.get("route"));
        else {
            if (args.containsKey("method")) route.put("method", args.get("method"));
            if (args.containsKey("path")) route.put("path", args.get("path"));
        }
        UpdateEndpointRequest req = new UpdateEndpointRequest(
                args.containsKey("name") ? (String) args.get("name") : existing.getName(),
                route, existing.getRequestSchema(), existing.getResponseSchema(),
                existing.getResponseMode(), existing.getScriptLanguage(), existing.getScriptContent());
        return endpointService.update(endpointId, req);
    }

    private Map<String, Object> deleteEndpoint(long endpointId) {
        endpointService.delete(endpointId);
        Map<String, Object> m = new LinkedHashMap<>();
        // 系统生成文案按请求 locale 渲染（Agent 消息会进对话与审计，须可翻译）
        m.put("message", messageSource == null ? "ui.agent.endpoint.deleted"
                : messageSource.getMessage("ui.agent.endpoint.deleted", new Object[]{endpointId},
                        org.springframework.context.i18n.LocaleContextHolder.getLocale()));
        return m;
    }

    @SuppressWarnings("unchecked")
    private SceneView createScene(Map<String, Object> args) {
        long endpointId = asLong(args.get("endpoint_id"));
        Integer priority = args.containsKey("priority") ? asInt(args.get("priority")) : 0;
        Map<String, Object> condition = args.containsKey("condition")
                ? (Map<String, Object>) args.get("condition") : new LinkedHashMap<>();
        String name = (String) args.get("name");
        for (SceneView scene : sceneService.listByEndpoint(endpointId)) {
            if (name.equals(scene.getName()) && priority.equals(scene.getPriority())
                    && condition.equals(scene.getCondition())) {
                return scene;
            }
        }
        CreateSceneRequest req = new CreateSceneRequest();
        req.setName(name);
        req.setPriority(priority);
        req.setCondition(condition);
        req.setResponsePayload((Map<String, Object>) args.get("response"));
        return sceneService.create(endpointId, req);
    }

    @SuppressWarnings("unchecked")
    private SceneView updateScene(Map<String, Object> args) {
        long sceneId = asLong(args.get("scene_id"));
        SceneEntity existing = sceneService.getOrThrow(sceneId);
        UpdateSceneRequest req = new UpdateSceneRequest();
        req.setName(args.containsKey("name") ? (String) args.get("name") : existing.getName());
        req.setPriority(args.containsKey("priority") ? asInt(args.get("priority"))
                : (existing.getPriority() == null ? 0 : existing.getPriority()));
        req.setCondition(args.containsKey("condition") ? (Map<String, Object>) args.get("condition")
                : existing.getCondition());
        req.setResponsePayload(args.containsKey("response") ? (Map<String, Object>) args.get("response")
                : existing.getResponsePayload());
        return sceneService.update(sceneId, req);
    }

    private Map<String, Object> deleteScene(long sceneId) {
        sceneService.delete(sceneId);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("message", "Scene " + sceneId + " 已删除");
        return m;
    }

    private AgentEndpointResult endpointResult(EndpointView endpoint) {
        return new AgentEndpointResult(endpoint.getId(), endpoint.getName(), endpoint.getRoute());
    }

    private AgentSceneResult sceneResult(SceneView scene) {
        return new AgentSceneResult(scene.getId(), scene.getName(), scene.getPriority(), scene.getCondition());
    }

    private long asLong(Object v) {
        if (v instanceof Number) return ((Number) v).longValue();
        return Long.parseLong(String.valueOf(v));
    }

    private int asInt(Object v) {
        if (v instanceof Number) return ((Number) v).intValue();
        return Integer.parseInt(String.valueOf(v));
    }

    private Map<String, Object> params(Object[]... fieldGroups) {
        Map<String, Object> props = new LinkedHashMap<>();
        List<String> required = new ArrayList<>();
        for (Object[] group : fieldGroups) {
            boolean isReq = (Boolean) group[0];
            String name = (String) group[1];
            String type = (String) group[2];
            String desc = (String) group[3];
            Map<String, Object> f = new LinkedHashMap<>();
            f.put("type", type);
            f.put("description", desc);
            props.put(name, f);
            if (isReq) required.add(name);
        }
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("type", "object");
        p.put("properties", props);
        p.put("required", required);
        return p;
    }

    private Object[] req(String name, String type, String desc) {
        return new Object[]{true, name, type, desc};
    }

    private Object[] opt(String name, String type, String desc) {
        return new Object[]{false, name, type, desc};
    }
}
