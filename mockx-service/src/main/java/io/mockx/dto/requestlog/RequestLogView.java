package io.mockx.dto.requestlog;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.Map;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class RequestLogView {
    private Long id;
    private String traceId;
    private Long serverId;
    private Long workspaceId;
    private String serverName;
    private Long endpointId;
    private String endpointName;
    private Long sceneId;
    private String sceneName;
    private boolean serverAvailable;
    private String protocol;
    private Map<String, Object> requestPayload;
    private Map<String, Object> responsePayload;
    private String status;
    private String errorMessage;
    private Long durationMs;
    private LocalDateTime createdAt;
}
