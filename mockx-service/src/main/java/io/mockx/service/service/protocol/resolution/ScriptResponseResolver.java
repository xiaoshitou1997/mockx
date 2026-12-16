package io.mockx.service.service.protocol.resolution;

import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.entity.SceneEntity;
import io.mockx.service.entity.enums.ProtocolEnum;
import io.mockx.service.entity.enums.ResponseModeEnum;
import io.mockx.service.service.ScriptEngineService;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import io.mockx.service.service.protocol.resolution.EndpointResponseResolver;
import io.mockx.service.service.protocol.resolution.ResponseResolution;


@Service
public class ScriptResponseResolver implements EndpointResponseResolver {

    private final ScriptEngineService scriptEngineService;

    public ScriptResponseResolver(ScriptEngineService scriptEngineService) {
        this.scriptEngineService = scriptEngineService;
    }

    @Override
    public ResponseResolution resolve(ProtocolEnum protocol, EndpointEntity endpoint, List<SceneEntity> scenes,
                                      Map<String, Object> requestPayload) {
        if (endpoint.getResponseMode() == ResponseModeEnum.SCENE) {
            return EndpointResponseResolver.SCENE_ONLY.resolve(protocol, endpoint, scenes, requestPayload);
        }
        return new ResponseResolution(null, scriptEngineService.executeScript(endpoint.getScriptLanguage(),
                endpoint.getScriptContent(), protocol.name(), requestPayload, endpoint.getServerId()));
    }
}
