package io.mockx.dto.endpoint;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.Map;

import io.mockx.enums.ResponseMode;

@Data
@AllArgsConstructor
public class EndpointView {
    private Long id;
    private Long serverId;
    private String name;
    private Map<String, Object> route;
    private Map<String, Object> requestSchema;
    private Map<String, Object> responseSchema;
    private ResponseMode responseMode;
    private String scriptLanguage;
    private String scriptContent;
    private LocalDateTime createdAt;
}
