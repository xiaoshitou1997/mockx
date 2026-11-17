package io.mockx.dto.dashboard;

import io.mockx.enums.Protocol;
import io.mockx.protocol.log.RequestLogStatus;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@AllArgsConstructor
public class RecentRequestView {
    private Long id;
    private Long serverId;
    private String serverName;
    private Protocol protocol;
    private RequestLogStatus status;
    private Long durationMs;
    private LocalDateTime createdAt;
}
