package io.mockx.service.service.protocol.resolution;

import io.mockx.service.entity.SceneEntity;
import io.mockx.service.entity.enums.ProtocolEnum;
import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.entity.enums.ResponseModeEnum;
import io.mockx.service.service.ScriptEngineService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.assertj.core.api.Assertions.assertThat;
import io.mockx.service.service.protocol.resolution.ResponseResolution;
import io.mockx.service.service.protocol.resolution.ScriptResponseResolver;

@ExtendWith(MockitoExtension.class)
class ScriptResponseResolverTest {

    @Mock ScriptEngineService scriptEngineService;

    @Test
    void sceneModeDelegatesToSceneOnly() {
        EndpointEntity endpoint = new EndpointEntity();
        endpoint.setResponseMode(ResponseModeEnum.SCENE);
        Map<String, Object> request = new LinkedHashMap<>();
        SceneEntity scene = new SceneEntity();
        scene.setId(9L);
        scene.setResponsePayload(mapOf("body", "from-scene"));
        List<SceneEntity> scenes = Collections.singletonList(scene);

        ScriptResponseResolver resolver = new ScriptResponseResolver(scriptEngineService);
        ResponseResolution result = resolver.resolve(ProtocolEnum.HTTP, endpoint, scenes, request);

        assertThat(result.getSceneId()).isEqualTo(9L);
        assertThat(result.getResponsePayload().get("body")).isEqualTo("from-scene");
        verify(scriptEngineService, never() ).executeScript(
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void scriptModeRunsScript() {
        EndpointEntity endpoint = new EndpointEntity();
        endpoint.setResponseMode(ResponseModeEnum.SCRIPT);
        endpoint.setScriptLanguage("js");
        endpoint.setScriptContent("response = {};");
        endpoint.setServerId(3L);
Map<String, Object> scriptResult = mapOf("status_code", 200, "body", "ran");
        when(scriptEngineService.executeScript("js", "response = {};", "HTTP", new LinkedHashMap<>(), endpoint.getServerId()))
                .thenReturn(scriptResult);

        ScriptResponseResolver resolver = new ScriptResponseResolver(scriptEngineService);
        ResponseResolution result = resolver.resolve(ProtocolEnum.HTTP, endpoint, Collections.emptyList(), new LinkedHashMap<>());

        assertThat(result.getSceneId()).isNull();
        assertThat(result.getResponsePayload()).isEqualTo(scriptResult);
        assertThat(result.hasResponse()).isTrue();
    }

    private static Map<String, Object> mapOf(Object... kvs) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kvs.length; i += 2) m.put((String) kvs[i], kvs[i + 1]);
        return m;
    }
}
