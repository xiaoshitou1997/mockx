package io.mockx.protocol.response;

import io.mockx.entity.EndpointEntity;
import io.mockx.entity.SceneEntity;
import io.mockx.enums.ProtocolEnum;
import io.mockx.enums.ResponseModeEnum;
import io.mockx.service.ScriptEngineService;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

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
        return new ResponseResolution(null, scriptEngineService.execute(endpoint.getScriptLanguage(),
                endpoint.getScriptContent(), protocol.name(), requestPayload, endpoint.getServerId()));
    }
}
