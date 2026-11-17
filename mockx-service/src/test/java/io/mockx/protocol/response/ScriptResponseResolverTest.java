package io.mockx.protocol.response;

import io.mockx.entity.SceneEntity;
import io.mockx.enums.Protocol;
import io.mockx.entity.EndpointEntity;
import io.mockx.enums.ResponseMode;
import io.mockx.service.ScriptEngineService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ScriptResponseResolverTest {

    @Mock ScriptEngineService scriptEngineService;

    @Test
    void sceneModeDelegatesToSceneOnly() {
        EndpointEntity endpoint = new EndpointEntity();
        endpoint.setResponseMode(ResponseMode.SCENE);
        Map<String, Object> request = new LinkedHashMap<>();
        SceneEntity scene = new SceneEntity();
        scene.setId(9L);
        scene.setResponsePayload(mapOf("body", "from-scene"));
        List<SceneEntity> scenes = Collections.singletonList(scene);

        ScriptResponseResolver resolver = new ScriptResponseResolver(scriptEngineService);
        ResponseResolution result = resolver.resolve(Protocol.HTTP, endpoint, scenes, request);

        assertEquals(9L, result.getSceneId());
        assertEquals("from-scene", result.getResponsePayload().get("body"));
        verify(scriptEngineService, never()).execute(
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void scriptModeRunsScript() {
        EndpointEntity endpoint = new EndpointEntity();
        endpoint.setResponseMode(ResponseMode.SCRIPT);
        endpoint.setScriptLanguage("js");
        endpoint.setScriptContent("response = {};");
        endpoint.setServerId(3L);
Map<String, Object> scriptResult = mapOf("status_code", 200, "body", "ran");
        when(scriptEngineService.execute("js", "response = {};", "HTTP", new LinkedHashMap<>(), endpoint.getServerId()))
                .thenReturn(scriptResult);

        ScriptResponseResolver resolver = new ScriptResponseResolver(scriptEngineService);
        ResponseResolution result = resolver.resolve(Protocol.HTTP, endpoint, Collections.emptyList(), new LinkedHashMap<>());

        assertNull(result.getSceneId());
        assertEquals(scriptResult, result.getResponsePayload());
        assertTrue(result.hasResponse());
    }

    private static Map<String, Object> mapOf(Object... kvs) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kvs.length; i += 2) m.put((String) kvs[i], kvs[i + 1]);
        return m;
    }
}