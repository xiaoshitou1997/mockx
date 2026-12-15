package io.mockx.service.request.scene;

import java.util.Map;



public record SceneDryRunReq(Map<String, Object> payload) {

    public Map<String, Object> safePayload() {
        return payload == null ? Map.of() : payload;
    }
}
