package io.mockx.service.service;


import io.mockx.service.response.scene.CreateSceneResp;
import io.mockx.service.response.endpoint.CreateEndpointResp;
import io.mockx.common.error.Asserts;
import io.mockx.common.error.CommonErrorCodeEnum;
import io.mockx.common.error.ServiceException;

import io.mockx.service.request.endpoint.CreateEndpointReq;
import io.mockx.service.response.endpoint.PageEndpointItem;
import io.mockx.service.request.endpoint.UpdateEndpointReq;
import io.mockx.service.request.scene.CreateSceneReq;
import io.mockx.service.response.scene.PageSceneItem;
import io.mockx.service.request.scene.UpdateSceneReq;
import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.entity.SceneEntity;
import io.mockx.service.entity.ServerEntity;
import io.mockx.service.entity.enums.ResponseModeEnum;
import io.mockx.common.util.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import io.mockx.service.entity.enums.AgentModeEnum;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import io.mockx.service.exception.AgentErrorCodeEnum;
import io.mockx.service.exception.EndpointErrorCodeEnum;
import io.mockx.service.exception.ServerErrorCodeEnum;
import io.mockx.service.entity.enums.ProtocolEnum;
import io.mockx.service.service.AgentToolExecution;
import io.mockx.service.service.EndpointService;

import io.mockx.service.service.SceneService;
import io.mockx.service.service.ServerService;

@Component
public class AgentToolHandler {

    private static final Logger log = LoggerFactory.getLogger(AgentToolHandler.class);

    public static final String SUBMIT_MOCK_PLAN = "submit_mock_plan";

    private static final String TOOL_GET_SERVER_INFO = "get_server_info";
    private static final String TOOL_CREATE_ENDPOINT = "create_endpoint";
    private static final String TOOL_UPDATE_ENDPOINT = "update_endpoint";
    private static final String TOOL_DELETE_ENDPOINT = "delete_endpoint";
    private static final String TOOL_CREATE_SCENE = "create_scene";
    private static final String TOOL_UPDATE_SCENE = "update_scene";
    private static final String TOOL_DELETE_SCENE = "delete_scene";
    private static final String TOOL_START_SERVER = "start_server";
    private static final String TOOL_STOP_SERVER = "stop_server";

    private static final String ROUTE_METHOD = "method";
    private static final String ROUTE_PATH = "path";
    private static final String DEFAULT_ROUTE_METHOD = "GET";
    private static final String DEFAULT_ROUTE_PATH = "/";

    private static final String MESSAGE_ENDPOINT_DELETED = "ui.agent.endpoint.deleted";
    private static final String MESSAGE_SCENE_DELETED = "ui.agent.scene.deleted.message";

    private final ServerService serverService;
    private final EndpointService endpointService;
    private final SceneService sceneService;
    private final MessageSource messageSource;

    public AgentToolHandler(MessageSource messageSource,
                           ServerService serverService, EndpointService endpointService, SceneService sceneService) {
        this.messageSource = messageSource;
        this.serverService = serverService;
        this.endpointService = endpointService;
        this.sceneService = sceneService;
    }

    public List<ToolSpec> toolDefinitions(AgentModeEnum mode, boolean endpointScoped) {
        List<ToolSpec> tools = new ArrayList<>();
        tools.add(ToolSpec.function(TOOL_GET_SERVER_INFO,
                "Get the server's protocol, run state, host/port, and all endpoints with their scenes; call this before proposing or making changes",
                params(req("server_id", "integer", "Server ID"))));
        if (mode == AgentModeEnum.PLAN) {
            tools.add(ToolSpec.function(SUBMIT_MOCK_PLAN,
                    "Submit a protocol-native mock plan draft for user review. The plan does not modify any endpoint or scene.",
                    params(req("plan", "object", mockPlanDescription()))));
            return tools;
        }
        if (!endpointScoped) {
            tools.add(ToolSpec.function(TOOL_CREATE_ENDPOINT, "Create endpoint",
                    params(req("server_id", "integer", "Server ID"), req("name", "string", "Endpoint name"),
                            req("route", "object", "Route fields native to the server's protocol"))));
            tools.add(ToolSpec.function(TOOL_UPDATE_ENDPOINT, "Update endpoint",
                    params(req("endpoint_id", "integer", "Endpoint ID"), opt("name", "string", "Endpoint name"),
                            opt("route", "object", "Route fields native to the server's protocol"))));
            tools.add(ToolSpec.function(TOOL_DELETE_ENDPOINT, "Delete endpoint",
                    params(req("endpoint_id", "integer", "Endpoint ID"))));
            tools.add(ToolSpec.function(TOOL_START_SERVER, "Start the server so it begins serving traffic (servers are created STOPPED)",
                    params(req("server_id", "integer", "Server ID"))));
            tools.add(ToolSpec.function(TOOL_STOP_SERVER, "Stop the server (also applies pending config for snapshot protocols COAP/SNMP)",
                    params(req("server_id", "integer", "Server ID"))));
            return tools;
        }
        tools.addAll(sceneToolDefinitions());
        tools.add(ToolSpec.function(TOOL_START_SERVER, "Start (or restart to apply pending config on snapshot protocols) the server",
                params(req("server_id", "integer", "Server ID"))));
        tools.add(ToolSpec.function(TOOL_STOP_SERVER, "Stop the server",
                params(req("server_id", "integer", "Server ID"))));
        return tools;
    }

    private String mockPlanDescription() {
        return "Full mock plan. Structure: {endpoints:[{name, route:{...protocol route fields}, scenes:[{name, "
                + "priority, condition (must be a JSON object, not an array; an empty condition marks the "
                + "default fallback scene), response:{...protocol-native payload fields}, "
                + "requestExample (object), expectedStatus (integer), expectedBodyFields (must be "
                + "a JSON object keyed by response field name with example values, not an array)}]}]}. "
                + "requestExample/expectedStatus/expectedBodyFields are required for HTTP scenes only. "
                + "All Map-typed fields must be object literals, not arrays.";
    }

    private List<ToolSpec> sceneToolDefinitions() {
        List<ToolSpec> tools = new ArrayList<>();
        tools.add(ToolSpec.function(TOOL_CREATE_SCENE, "Create scene",
                params(req("endpoint_id", "integer", "Endpoint ID"), req("name", "string", "Scene name"),
                        req("response", "object", "Protocol-native scene response payload"),
                        opt("condition", "object", "Protocol-native match condition; an empty object marks the default fallback scene"),
                        opt("priority", "integer", "Priority"))));
        tools.add(ToolSpec.function(TOOL_UPDATE_SCENE, "Update scene",
                params(req("scene_id", "integer", "Scene ID"), opt("name", "string", "Scene name"),
                        opt("response", "object", "Protocol-native scene response payload"),
                        opt("condition", "object", "Protocol-native match condition; an empty object marks the default fallback scene"),
                        opt("priority", "integer", "Priority"))));
        tools.add(ToolSpec.function(TOOL_DELETE_SCENE, "Delete scene",
                params(req("scene_id", "integer", "Scene ID"))));
        return tools;
    }

    public String execute(AgentToolExecution execution) {
        try {
            validateScope(execution);
            return JsonUtils.write(ToolExecutionResult.ok(executeTool(execution)));
        } catch (Exception e) {
            String message = e instanceof ServiceException biz
                    ? String.valueOf(biz.getErrorCode().getCode()) : String.valueOf(CommonErrorCodeEnum.COMMON_INTERNAL_ERROR.getCode());
            log.warn("Agent tool execution failed: tool={}", execution.functionName(), e);
            return JsonUtils.write(ToolExecutionResult.fail(message));
        }
    }

    private Object executeTool(AgentToolExecution execution) {
        Map<String, Object> args = execution.arguments();
        switch (execution.functionName()) {
            case TOOL_GET_SERVER_INFO:
                return getServerInfo(asLong(args.get("server_id")));
            case TOOL_CREATE_ENDPOINT:
                return endpointResult(createEndpoint(args));
            case TOOL_UPDATE_ENDPOINT:
                return endpointResult(updateEndpoint(args));
            case TOOL_DELETE_ENDPOINT:
                return deleteEndpoint(asLong(args.get("endpoint_id")));
            case TOOL_CREATE_SCENE:
                return sceneResult(createScene(args));
            case TOOL_UPDATE_SCENE:
                return sceneResult(updateScene(args));
            case TOOL_DELETE_SCENE:
                return deleteScene(asLong(args.get("scene_id")));
            case TOOL_START_SERVER:
                serverService.start(asLong(args.get("server_id")));
                return Map.of("started", true, "serverId", asLong(args.get("server_id")));
            case TOOL_STOP_SERVER:
                serverService.stop(asLong(args.get("server_id")));
                return Map.of("stopped", true, "serverId", asLong(args.get("server_id")));
            default:
                Asserts.isTrue(false, AgentErrorCodeEnum.TOOL_NAME_UNKNOWN);
                return null;
        }
    }

    private void validateScope(AgentToolExecution execution) {
        String functionName = execution.functionName();
        Map<String, Object> args = execution.arguments();
        Long serverId = execution.serverId();
        Long scopedEndpointId = execution.scopedEndpointId();
        if (TOOL_GET_SERVER_INFO.equals(functionName) || TOOL_CREATE_ENDPOINT.equals(functionName)
                || TOOL_START_SERVER.equals(functionName) || TOOL_STOP_SERVER.equals(functionName)) {
            Asserts.isTrue(asLong(args.get("server_id")) == serverId, ServerErrorCodeEnum.SERVER_FORBIDDEN);
            return;
        }
        if (functionName.endsWith("endpoint")) {
            EndpointEntity endpoint = endpointService.getOrThrow(asLong(args.get("endpoint_id")));
            requireEndpointScope(endpoint, serverId, scopedEndpointId);
            return;
        }
        if (functionName.endsWith("scene")) {
            long endpointId = TOOL_CREATE_SCENE.equals(functionName) ? asLong(args.get("endpoint_id"))
                    : sceneService.getOrThrow(asLong(args.get("scene_id"))).getEndpointId();
            requireEndpointScope(endpointService.getOrThrow(endpointId), serverId, scopedEndpointId);
        }
    }

    private void requireEndpointScope(EndpointEntity endpoint, Long serverId, Long scopedEndpointId) {
        boolean inScope = serverId.equals(endpoint.getServerId())
                && (scopedEndpointId == null || scopedEndpointId.equals(endpoint.getId()));
        Asserts.isTrue(inScope, EndpointErrorCodeEnum.ENDPOINT_FORBIDDEN);
    }

    private AgentServerSnapshot getServerInfo(long serverId) {
        ServerEntity server = serverService.getOrThrow(serverId);
        List<PageEndpointItem> endpoints = endpointService.listByServer(serverId);
        Map<Long, List<PageSceneItem>> scenesByEndpoint = sceneService.listByEndpoints(
                endpoints.stream().map(PageEndpointItem::getId).collect(Collectors.toList()));
        List<AgentEndpointSnapshot> epList = new ArrayList<>();
        for (PageEndpointItem ep : endpoints) {
            epList.add(new AgentEndpointSnapshot(ep.getId(), ep.getName(), ep.getRoute(),
                    sceneInfos(scenesByEndpoint.getOrDefault(ep.getId(), List.of()))));
        }
        return new AgentServerSnapshot(
                server.getId(), server.getName(), server.getProtocol().name(),
                server.getPort(), server.getStatus().name(), epList);
    }

    private List<AgentSceneSnapshot> sceneInfos(List<PageSceneItem> scenes) {
        List<AgentSceneSnapshot> infos = new ArrayList<>();
        for (PageSceneItem sc : scenes) {
            infos.add(new AgentSceneSnapshot(sc.getId(), sc.getName(), sc.getPriority(),
                    sc.getCondition(), sc.getResponsePayload()));
        }
        return infos;
    }

    @SuppressWarnings("unchecked")
    private AgentEndpointReceipt createEndpoint(Map<String, Object> args) {
        long serverId = asLong(args.get("server_id"));
        Map<String, Object> route = routeOf(args);
        for (PageEndpointItem endpoint : endpointService.listByServer(serverId)) {
            if (route.equals(endpoint.getRoute())) {
                return new AgentEndpointReceipt(endpoint.getId(), endpoint.getName(), endpoint.getRoute());
            }
        }
        CreateEndpointReq req = new CreateEndpointReq(
                (String) args.get("name"), route,
                (Map<String, Object>) args.get("request_schema"),
                (Map<String, Object>) args.get("response_schema"),
                ResponseModeEnum.SCENE, null, null);
        CreateEndpointResp created = endpointService.create(serverId, req);
        return new AgentEndpointReceipt(created.getId(), req.getName(), req.getRoute());
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> routeOf(Map<String, Object> args) {
        Map<String, Object> route = new LinkedHashMap<>();
        if (args.containsKey("route")) {
            route.putAll((Map<String, Object>) args.get("route"));
        }
        if (route.isEmpty()) {
            route.put(ROUTE_METHOD, args.getOrDefault(ROUTE_METHOD, DEFAULT_ROUTE_METHOD));
            route.put(ROUTE_PATH, args.getOrDefault(ROUTE_PATH, DEFAULT_ROUTE_PATH));
        }
        return route;
    }

    @SuppressWarnings("unchecked")
    private AgentEndpointReceipt updateEndpoint(Map<String, Object> args) {
        long endpointId = asLong(args.get("endpoint_id"));
        EndpointEntity existing = endpointService.getOrThrow(endpointId);
        Map<String, Object> route = new LinkedHashMap<>(existing.getRoute());
        if (args.containsKey("route")) {
            route = new LinkedHashMap<>((Map<String, Object>) args.get("route"));
        } else {
            if (args.containsKey(ROUTE_METHOD)) {
                route.put(ROUTE_METHOD, args.get(ROUTE_METHOD));
            }
            if (args.containsKey(ROUTE_PATH)) {
                route.put(ROUTE_PATH, args.get(ROUTE_PATH));
            }
        }
        UpdateEndpointReq req = new UpdateEndpointReq(
                args.containsKey("name") ? (String) args.get("name") : existing.getName(),
                route, existing.getRequestSchema(), existing.getResponseSchema(),
                existing.getResponseMode(), existing.getScriptLanguage(), existing.getScriptContent());
        endpointService.update(endpointId, req);
        return new AgentEndpointReceipt(endpointId, req.getName(), req.getRoute());
    }

    private Map<String, Object> deleteEndpoint(long endpointId) {
        endpointService.delete(endpointId);
        return deletedMessage(MESSAGE_ENDPOINT_DELETED, endpointId);
    }

    @SuppressWarnings("unchecked")
    private AgentSceneReceipt createScene(Map<String, Object> args) {
        long endpointId = asLong(args.get("endpoint_id"));
        Integer priority = args.containsKey("priority") ? asInt(args.get("priority")) : 0;
        Map<String, Object> condition = args.containsKey("condition")
                ? (Map<String, Object>) args.get("condition") : new LinkedHashMap<>();
        String name = (String) args.get("name");
        for (PageSceneItem scene : sceneService.listByEndpoint(endpointId)) {
            if (name.equals(scene.getName()) && priority.equals(scene.getPriority())
                    && condition.equals(scene.getCondition())) {
                return new AgentSceneReceipt(scene.getId(), scene.getName(), scene.getPriority(), scene.getCondition());
            }
        }
        CreateSceneReq req = new CreateSceneReq();
        req.setName(name);
        req.setPriority(priority);
        req.setCondition(condition);
        req.setResponsePayload((Map<String, Object>) args.get("response"));
        CreateSceneResp created = sceneService.create(endpointId, req);
        return new AgentSceneReceipt(created.getId(), req.getName(), req.getPriority(), req.getCondition());
    }

    @SuppressWarnings("unchecked")
    private AgentSceneReceipt updateScene(Map<String, Object> args) {
        long sceneId = asLong(args.get("scene_id"));
        SceneEntity existing = sceneService.getOrThrow(sceneId);
        UpdateSceneReq req = new UpdateSceneReq();
        req.setName(args.containsKey("name") ? (String) args.get("name") : existing.getName());
        req.setPriority(args.containsKey("priority") ? asInt(args.get("priority"))
                : (existing.getPriority() == null ? 0 : existing.getPriority()));
        req.setCondition(args.containsKey("condition") ? (Map<String, Object>) args.get("condition")
                : existing.getCondition());
        req.setResponsePayload(args.containsKey("response") ? (Map<String, Object>) args.get("response")
                : existing.getResponsePayload());
        sceneService.update(sceneId, req);
        return new AgentSceneReceipt(sceneId, req.getName(), req.getPriority(), req.getCondition());
    }

    private Map<String, Object> deleteScene(long sceneId) {
        sceneService.delete(sceneId);
        return deletedMessage(MESSAGE_SCENE_DELETED, sceneId);
    }

    private Map<String, Object> deletedMessage(String messageKey, long id) {
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("message", messageSource == null ? messageKey
                : messageSource.getMessage(messageKey, new Object[]{id}, LocaleContextHolder.getLocale()));
        return message;
    }


    private AgentEndpointReceipt endpointResult(AgentEndpointReceipt endpoint) {
        return new AgentEndpointReceipt(endpoint.getId(), endpoint.getName(), endpoint.getRoute());
    }

    private AgentSceneReceipt sceneResult(AgentSceneReceipt scene) {
        return new AgentSceneReceipt(scene.getId(), scene.getName(), scene.getPriority(), scene.getCondition());
    }

    private AgentEndpointReceipt endpointResult(PageEndpointItem endpoint) {
        return new AgentEndpointReceipt(endpoint.getId(), endpoint.getName(), endpoint.getRoute());
    }

    private AgentSceneReceipt sceneResult(PageSceneItem scene) {
        return new AgentSceneReceipt(scene.getId(), scene.getName(), scene.getPriority(), scene.getCondition());
    }

    private long asLong(Object v) {
        if (v instanceof Number) {
            return ((Number) v).longValue();
        }
        try {
            return Long.parseLong(String.valueOf(v));
        } catch (NumberFormatException e) {
            throw Asserts.fail(AgentErrorCodeEnum.TOOL_ARGUMENTS_INVALID);
        }
    }

    private int asInt(Object v) {
        if (v instanceof Number) {
            return ((Number) v).intValue();
        }
        try {
            return Integer.parseInt(String.valueOf(v));
        } catch (NumberFormatException e) {
            throw Asserts.fail(AgentErrorCodeEnum.TOOL_ARGUMENTS_INVALID);
        }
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
            if (isReq) {
                required.add(name);
            }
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
