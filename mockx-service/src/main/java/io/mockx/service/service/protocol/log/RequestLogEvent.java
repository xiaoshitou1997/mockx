package io.mockx.service.service.protocol.log;

import io.mockx.service.entity.enums.ProtocolEnum;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.Map;

import io.mockx.service.service.protocol.log.RequestLogStatusEnum;

@Data
@AllArgsConstructor
public class RequestLogEvent {

    public static final String ROUTE = "route";

    public static final String FAULT_PREFIX = "fault:";

    private String traceId;
    private Long serverId;
    private Long endpointId;
    private Long sceneId;
    private ProtocolEnum protocol;
    private Map<String, Object> requestPayload;
    private Map<String, Object> responsePayload;
    private RequestLogStatusEnum status;
    private String errorMessage;
    private long durationMs;
}
