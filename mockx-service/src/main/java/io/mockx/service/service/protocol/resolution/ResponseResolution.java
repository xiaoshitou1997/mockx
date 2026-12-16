package io.mockx.service.service.protocol.resolution;

import java.util.Map;

import lombok.AllArgsConstructor;
import lombok.Getter;


@Getter
@AllArgsConstructor
public class ResponseResolution {

    private final Long sceneId;
    private final Map<String, Object> responsePayload;

    public boolean hasResponse() {
        return responsePayload != null;
    }
}
