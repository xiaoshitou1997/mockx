package io.mockx.protocol.response;

import io.mockx.entity.EndpointEntity;
import io.mockx.entity.SceneEntity;
import io.mockx.enums.ProtocolEnum;
import io.mockx.protocol.match.SceneSelection;
import io.mockx.protocol.match.SceneSelector;
import io.mockx.protocol.templating.PayloadInterpolator;

import java.util.List;
import java.util.Map;

public interface EndpointResponseResolver {

    ResponseResolution resolve(ProtocolEnum protocol, EndpointEntity endpoint, List<SceneEntity> scenes,
                               Map<String, Object> requestPayload);

    EndpointResponseResolver SCENE_ONLY = (protocol, endpoint, scenes, requestPayload) -> {
        SceneSelection selection = SceneSelector.select(scenes, requestPayload);
        if (!selection.hasScene()) {
            return new ResponseResolution(null, null);
        }
        Map<String, Object> payload = PayloadInterpolator.interpolatePayload(
                selection.getScene().getResponsePayload(), requestPayload);
        return new ResponseResolution(selection.getScene().getId(), payload);
    };
}
