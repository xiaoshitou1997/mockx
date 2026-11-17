package io.mockx.service;

import io.mockx.dto.endpoint.EndpointView;
import io.mockx.dto.llm.ToolExecutionResult;
import io.mockx.entity.EndpointEntity;
import io.mockx.dto.scene.SceneView;
import io.mockx.enums.ResponseMode;
import io.mockx.enums.AgentMode;
import io.mockx.util.JsonUtils;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MockxAgentToolsTest {
    @Test
    void createEndpointReturnsExistingRouteWithoutCreatingDuplicate() {
        EndpointService endpointService = mock(EndpointService.class);
        Map<String, Object> route = new LinkedHashMap<>();
        route.put("method", "GET");
        route.put("path", "/payments");
        EndpointView existing = new EndpointView(1L, 2L, "payments", route, null, null,
                ResponseMode.SCENE, null, null, null);
        when(endpointService.listByServer(2L)).thenReturn(Collections.singletonList(existing));
        MockxAgentTools tools = new MockxAgentTools(mock(ServerService.class), endpointService, mock(SceneService.class));

        ToolExecutionResult result = JsonUtils.read(tools.execute("create_endpoint", endpointArgs(), 2L, null), ToolExecutionResult.class);

        assertTrue(result.isSuccess());
        verify(endpointService, never()).create(eq(2L), any());
    }

    @Test
    void createSceneReturnsExistingSceneWithoutCreatingDuplicate() {
        SceneService sceneService = mock(SceneService.class);
        Map<String, Object> condition = Collections.singletonMap("status", "SUCCESS");
        SceneView existing = new SceneView(3L, 4L, "success", 0, condition,
                Collections.singletonMap("code", "SUCCESS"), null);
        when(sceneService.listByEndpoint(4L)).thenReturn(Collections.singletonList(existing));
        EndpointService endpointService = mock(EndpointService.class);
        EndpointEntity endpoint = new EndpointEntity();
        endpoint.setId(4L);
        endpoint.setServerId(4L);
        when(endpointService.getOrThrow(4L)).thenReturn(endpoint);
        MockxAgentTools tools = new MockxAgentTools(mock(ServerService.class), endpointService, sceneService);

        ToolExecutionResult result = JsonUtils.read(tools.execute("create_scene", sceneArgs(condition), 4L, null), ToolExecutionResult.class);

        assertTrue(result.isSuccess());
        verify(sceneService, never()).create(eq(4L), any());
    }

    @Test
    void toolDefinitionsExposeOnlyPlanToolsInPlanMode() {
        MockxAgentTools tools = new MockxAgentTools(mock(ServerService.class), mock(EndpointService.class), mock(SceneService.class));

        assertEquals(2, tools.toolDefinitions(AgentMode.PLAN, false).size());
        assertEquals(7, tools.toolDefinitions(AgentMode.BUILD, false).size());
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
