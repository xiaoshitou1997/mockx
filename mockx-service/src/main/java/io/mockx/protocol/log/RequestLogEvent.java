package io.mockx.protocol.log;

import io.mockx.enums.Protocol;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.Map;

@Data
@AllArgsConstructor
public class RequestLogEvent {
    private String traceId;
    private Long serverId;
    private Long endpointId;
    private Long sceneId;
    private Protocol protocol;
    private Map<String, Object> requestPayload;
    private Map<String, Object> responsePayload;
    private RequestLogStatus status;
    private String errorMessage;
    private long durationMs;
}
