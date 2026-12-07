package io.mockx.service.service;


import io.mockx.service.response.scene.UpdateSceneResponse;
import io.mockx.service.response.scene.CreateSceneResponse;
import io.mockx.service.response.endpoint.UpdateEndpointResponse;
import io.mockx.service.response.endpoint.CreateEndpointResponse;
import io.mockx.common.error.Asserts;
import io.mockx.common.error.CommonErrorCodeEnum;
import io.mockx.common.error.ServiceException;

import io.mockx.service.request.endpoint.CreateEndpointRequest;
import io.mockx.service.response.endpoint.ListEndpointResponseItem;
import io.mockx.service.request.endpoint.UpdateEndpointRequest;
import io.mockx.service.integration.llm.OpenAiToolDefinition;
import io.mockx.service.integration.llm.AgentEndpointResult;
import io.mockx.service.integration.llm.AgentSceneResult;
import io.mockx.service.integration.llm.ToolExecutionResult;
import io.mockx.service.request.scene.CreateSceneRequest;
import io.mockx.service.response.scene.ListSceneResponseItem;
import io.mockx.service.request.scene.UpdateSceneRequest;
import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.entity.SceneEntity;
import io.mockx.service.entity.ServerEntity;
import io.mockx.service.enums.ResponseModeEnum;
import io.mockx.service.response.llm.ServerInfoResponse;
import io.mockx.service.response.llm.EndpointInfoResponse;
import io.mockx.service.response.llm.SceneInfoResponse;
import io.mockx.common.util.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import io.mockx.service.enums.AgentModeEnum;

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
import io.mockx.service.enums.ProtocolEnum;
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

    private static final String ROUTE_METHOD = "method";
    private static final String ROUTE_PATH = "path";
    private static final String DEFAULT_ROUTE_METHOD = "GET";
    private static final String DEFAULT_ROUTE_PATH = "/";

    private static final String MESSAGE_ENDPOINT_DELETED = "ui.agent.endpoint.deleted";
    private static final String MESSAGE_SCENE_DELETED = "ui.agent.scene.deleted";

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

    public List<OpenAiToolDefinition> toolDefinitions(AgentModeEnum mode, boolean endpointScoped) {
        List<OpenAiToolDefinition> tools = new ArrayList<>();
        tools.add(OpenAiToolDefinition.function(TOOL_GET_SERVER_INFO,
                "Get current server info including all endpoints and scenes",
                params(req("server_id", "integer", "Server ID"))));
        if (mode == AgentModeEnum.PLAN) {
            tools.add(OpenAiToolDefinition.function(SUBMIT_MOCK_PLAN,
                    "Submit a protocol-native mock plan draft for user review. The plan does not modify any endpoint or scene.",
                    params(req("plan", "object", mockPlanDescription()))));
            return tools;
        }
        if (!endpointScoped) {
            tools.add(OpenAiToolDefinition.function(TOOL_CREATE_ENDPOINT, "Create endpoint",
                    params(req("server_id", "integer", "Server ID"), req("name", "string", "Endpoint name"),
                            req("route", "object", "ProtocolEnum-native route fields"))));
            tools.add(OpenAiToolDefinition.function(TOOL_UPDATE_ENDPOINT, "Update endpoint",
                    params(req("endpoint_id", "integer", "Endpoint ID"), opt("name", "string", "Endpoint name"),
                            opt("route", "object", "ProtocolEnum-native route fields"))));
            tools.add(OpenAiToolDefinition.function(TOOL_DELETE_ENDPOINT, "Delete endpoint",
                    params(req("endpoint_id", "integer", "Endpoint ID"))));
            return tools;
        }
        tools.addAll(sceneToolDefinitions());
        return tools;
    }

    private String mockPlanDescription() {
        return "Full mock plan. Structure: {endpoints:[{name, route:{...protocol route fields}, scenes:[{name, "
                + "priority, condition (must be a JSON object, not an array), response:{...}, "
                + "requestExample (object), expectedStatus (integer), expectedBodyFields (must be "
                + "a JSON object keyed by response field name with example values, not an array)}]}]}."
                + "All Map-typed fields must be object literals, not arrays.";
    }

    private List<OpenAiToolDefinition> sceneToolDefinitions() {
        List<OpenAiToolDefinition> tools = new ArrayList<>();
        tools.add(OpenAiToolDefinition.function(TOOL_CREATE_SCENE, "Create scene",
                params(req("endpoint_id", "integer", "Endpoint ID"), req("name", "string", "Scene name"),
                        req("response", "object", "Response payload"), opt("condition", "object", "Match condition"),
                        opt("priority", "integer", "Priority"))));
        tools.add(OpenAiToolDefinition.function(TOOL_UPDATE_SCENE, "Update scene",
                params(req("scene_id", "integer", "Scene ID"), opt("name", "string", "Scene name"),
                        opt("response", "object", "Response payload"), opt("condition", "object", "Match condition"),
                        opt("priority", "integer", "Priority"))));
        tools.add(OpenAiToolDefinition.function(TOOL_DELETE_SCENE, "Delete scene",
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
        if (TOOL_GET_SERVER_INFO.equals(functionName) || TOOL_CREATE_ENDPOINT.equals(functionName)) {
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

    private ServerInfoResponse getServerInfo(long serverId) {
        ServerEntity server = serverService.getOrThrow(serverId);
        List<ListEndpointResponseItem> endpoints = endpointService.listByServer(serverId).getItems();
        Map<Long, List<ListSceneResponseItem>> scenesByEndpoint = sceneService.listByEndpoints(
                endpoints.stream().map(ListEndpointResponseItem::getId).collect(Collectors.toList()));
        List<EndpointInfoResponse> epList = new ArrayList<>();
        for (ListEndpointResponseItem ep : endpoints) {
            epList.add(new EndpointInfoResponse(ep.getId(), ep.getName(), ep.getRoute(),
                    sceneInfos(scenesByEndpoint.getOrDefault(ep.getId(), List.of()))));
        }
        return new ServerInfoResponse(
                server.getId(), server.getName(), server.getProtocol().name(),
                server.getPort(), server.getStatus().name(), epList);
    }

    private List<SceneInfoResponse> sceneInfos(List<ListSceneResponseItem> scenes) {
        List<SceneInfoResponse> infos = new ArrayList<>();
        for (ListSceneResponseItem sc : scenes) {
            infos.add(new SceneInfoResponse(sc.getId(), sc.getName(), sc.getPriority(),
                    sc.getCondition(), sc.getResponsePayload()));
        }
        return infos;
    }

    @SuppressWarnings("unchecked")
    private CreateEndpointResponse createEndpoint(Map<String, Object> args) {
        long serverId = asLong(args.get("server_id"));
        Map<String, Object> route = routeOf(args);
        for (ListEndpointResponseItem endpoint : endpointService.listByServer(serverId).getItems()) {
            if (route.equals(endpoint.getRoute())) {
                return new CreateEndpointResponse(endpoint);
            }
        }
        CreateEndpointRequest req = new CreateEndpointRequest(
                (String) args.get("name"), route,
                (Map<String, Object>) args.get("request_schema"),
                (Map<String, Object>) args.get("response_schema"),
                ResponseModeEnum.SCENE, null, null);
        return endpointService.create(serverId, req);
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
    private UpdateEndpointResponse updateEndpoint(Map<String, Object> args) {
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
        UpdateEndpointRequest req = new UpdateEndpointRequest(
                args.containsKey("name") ? (String) args.get("name") : existing.getName(),
                route, existing.getRequestSchema(), existing.getResponseSchema(),
                existing.getResponseMode(), existing.getScriptLanguage(), existing.getScriptContent());
        return endpointService.update(endpointId, req);
    }

    private Map<String, Object> deleteEndpoint(long endpointId) {
        endpointService.delete(endpointId);
        return deletedMessage(MESSAGE_ENDPOINT_DELETED, endpointId);
    }

    @SuppressWarnings("unchecked")
    private CreateSceneResponse createScene(Map<String, Object> args) {
        long endpointId = asLong(args.get("endpoint_id"));
        Integer priority = args.containsKey("priority") ? asInt(args.get("priority")) : 0;
        Map<String, Object> condition = args.containsKey("condition")
                ? (Map<String, Object>) args.get("condition") : new LinkedHashMap<>();
        String name = (String) args.get("name");
        for (ListSceneResponseItem scene : sceneService.listByEndpoint(endpointId).getItems()) {
            if (name.equals(scene.getName()) && priority.equals(scene.getPriority())
                    && condition.equals(scene.getCondition())) {
                return new CreateSceneResponse(scene);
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
    private UpdateSceneResponse updateScene(Map<String, Object> args) {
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
        return deletedMessage(MESSAGE_SCENE_DELETED, sceneId);
    }

    private Map<String, Object> deletedMessage(String messageKey, long id) {
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("message", messageSource == null ? messageKey
                : messageSource.getMessage(messageKey, new Object[]{id}, LocaleContextHolder.getLocale()));
        return message;
    }


    private AgentEndpointResult endpointResult(CreateEndpointResponse endpoint) {
        return new AgentEndpointResult(endpoint.getId(), endpoint.getName(), endpoint.getRoute());
    }

    private AgentEndpointResult endpointResult(UpdateEndpointResponse endpoint) {
        return new AgentEndpointResult(endpoint.getId(), endpoint.getName(), endpoint.getRoute());
    }

    private AgentSceneResult sceneResult(CreateSceneResponse scene) {
        return new AgentSceneResult(scene.getId(), scene.getName(), scene.getPriority(), scene.getCondition());
    }

    private AgentSceneResult sceneResult(UpdateSceneResponse scene) {
        return new AgentSceneResult(scene.getId(), scene.getName(), scene.getPriority(), scene.getCondition());
    }

    private AgentEndpointResult endpointResult(ListEndpointResponseItem endpoint) {
        return new AgentEndpointResult(endpoint.getId(), endpoint.getName(), endpoint.getRoute());
    }

    private AgentSceneResult sceneResult(ListSceneResponseItem scene) {
        return new AgentSceneResult(scene.getId(), scene.getName(), scene.getPriority(), scene.getCondition());
    }

    private long asLong(Object v) {
        if (v instanceof Number) {
            return ((Number) v).longValue();
        }
        try {
            return Long.parseLong(String.valueOf(v));
        } catch (NumberFormatException e) {
            throw new ServiceException(AgentErrorCodeEnum.TOOL_ARGUMENTS_INVALID);
        }
    }

    private int asInt(Object v) {
        if (v instanceof Number) {
            return ((Number) v).intValue();
        }
        try {
            return Integer.parseInt(String.valueOf(v));
        } catch (NumberFormatException e) {
            throw new ServiceException(AgentErrorCodeEnum.TOOL_ARGUMENTS_INVALID);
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
