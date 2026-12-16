package io.mockx.service.service.protocol.resolution;

import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.entity.SceneEntity;
import io.mockx.service.entity.enums.ProtocolEnum;
import io.mockx.service.service.protocol.match.SceneSelection;
import io.mockx.service.service.protocol.match.SceneResolver;
import io.mockx.service.service.protocol.templating.PayloadInterpolator;

import java.util.List;
import java.util.Map;

import io.mockx.service.service.protocol.resolution.ResponseResolution;

public interface EndpointResponseResolver {

    ResponseResolution resolve(ProtocolEnum protocol, EndpointEntity endpoint, List<SceneEntity> scenes,
                               Map<String, Object> requestPayload);

    EndpointResponseResolver SCENE_ONLY = (protocol, endpoint, scenes, requestPayload) -> {
        SceneSelection selection = SceneResolver.resolve(scenes, requestPayload);
        if (!selection.hasScene()) {
            return new ResponseResolution(null, null);
        }
        Map<String, Object> payload = PayloadInterpolator.interpolatePayload(
                selection.getScene().getResponsePayload(), requestPayload);
        return new ResponseResolution(selection.getScene().getId(), payload);
    };
}
