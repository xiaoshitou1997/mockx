package io.mockx.service.service;
import io.mockx.service.response.scene.ListSceneResponse;
import io.mockx.service.response.endpoint.ListEndpointResponse;
import org.junit.jupiter.api.BeforeAll;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.SerializationFeature;

import io.mockx.service.response.endpoint.PageEndpointResponseItem;
import io.mockx.service.integration.llm.ToolExecutionResult;
import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.response.scene.PageSceneResponseItem;
import io.mockx.service.enums.ResponseModeEnum;
import io.mockx.service.integration.llm.OpenAiToolDefinition;
import io.mockx.service.enums.AgentModeEnum;
import io.mockx.common.util.JsonUtils;
import io.mockx.common.util.MatchUtils;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.assertj.core.api.Assertions.assertThat;
import io.mockx.service.service.AgentToolExecution;
import io.mockx.service.service.EndpointService;
import io.mockx.service.service.AgentToolHandler;
import io.mockx.service.service.SceneService;
import io.mockx.service.service.ServerService;

class AgentToolHandlerTest {
    @BeforeAll
    static void initMappers() {
        JsonMapper mapper = JsonMapper.builder()
                .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
                .build();
        JsonUtils.setMapperForTesting(mapper);
        MatchUtils.setMapperForTesting(mapper);
    }

    @Test
    void createEndpointReturnsExistingRouteWithoutCreatingDuplicate() {
        EndpointService endpointService = mock(EndpointService.class);
        Map<String, Object> route = new LinkedHashMap<>();
        route.put("method", "GET");
        route.put("path", "/payments");
        PageEndpointResponseItem existing = new PageEndpointResponseItem(1L, 2L, "payments", route, null, null,
                ResponseModeEnum.SCENE, null, null, null);
        when(endpointService.listByServer(2L)).thenReturn(new ListEndpointResponse(Collections.singletonList(existing)));
        AgentToolHandler tools = new AgentToolHandler(null, mock(ServerService.class), endpointService, mock(SceneService.class));

        ToolExecutionResult result = JsonUtils.read(tools.execute(new AgentToolExecution("create_endpoint", endpointArgs(), 2L, null)), ToolExecutionResult.class);

        assertThat(result.isSuccess()).isTrue();
        verify(endpointService, never()).create(eq(2L), any());
    }

    @Test
    void createSceneReturnsExistingSceneWithoutCreatingDuplicate() {
        SceneService sceneService = mock(SceneService.class);
        Map<String, Object> condition = Collections.singletonMap("status", "SUCCESS");
        PageSceneResponseItem existing = new PageSceneResponseItem(3L, 4L, "success", 0, condition,
                Collections.singletonMap("code", "SUCCESS"), null);
        when(sceneService.listByEndpoint(4L)).thenReturn(new ListSceneResponse(Collections.singletonList(existing)));
        EndpointService endpointService = mock(EndpointService.class);
        EndpointEntity endpoint = new EndpointEntity();
        endpoint.setId(4L);
        endpoint.setServerId(4L);
        when(endpointService.getOrThrow(4L)).thenReturn(endpoint);
        AgentToolHandler tools = new AgentToolHandler(null, mock(ServerService.class), endpointService, sceneService);

        ToolExecutionResult result = JsonUtils.read(tools.execute(new AgentToolExecution("create_scene", sceneArgs(condition), 4L, null)), ToolExecutionResult.class);

        assertThat(result.isSuccess()).isTrue();
        verify(sceneService, never()).create(eq(4L), any());
    }

    @Test
    void toolDefinitionsExposeOnlyPlanToolsInPlanMode() {
        AgentToolHandler tools = new AgentToolHandler(null, mock(ServerService.class), mock(EndpointService.class), mock(SceneService.class));

        assertThat(toolNames(tools.toolDefinitions(AgentModeEnum.PLAN, false)))
                .containsExactly("get_server_info", "submit_mock_plan");
        assertThat(toolNames(tools.toolDefinitions(AgentModeEnum.BUILD, false)))
                .containsExactly("get_server_info", "create_endpoint", "update_endpoint", "delete_endpoint");
        assertThat(toolNames(tools.toolDefinitions(AgentModeEnum.BUILD, true)))
                .containsExactly("get_server_info", "create_scene", "update_scene", "delete_scene");
    }

    private List<String> toolNames(List<OpenAiToolDefinition> definitions) {
        return definitions.stream().map(definition -> definition.getFunction().getName()).toList();
    }

    private static Map<String, Object> endpointArgs() {
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("server_id", 2L);
        args.put("name", "payments");
        args.put("method", "GET");
        args.put("path", "/payments");
        return args;
    }

    private static Map<String, Object> sceneArgs(Map<String, Object> condition) {
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("endpoint_id", 4L);
        args.put("name", "success");
        args.put("priority", 0);
        args.put("condition", condition);
        args.put("response", Collections.singletonMap("code", "SUCCESS"));
        return args;
    }
}
