package io.mockx.dto.requestlog;

import io.mockx.enums.Protocol;
import io.mockx.protocol.log.RequestLogStatus;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class RequestLogQuery {
    private long page = 1;
    private long size = 20;
    private Long serverId;
    private Long endpointId;
    private Protocol protocol;
    private RequestLogStatus status;
    private String traceId;
    private String keyword;
    private LocalDateTime from;
    private LocalDateTime to;
}
