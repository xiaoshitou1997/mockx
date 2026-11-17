package io.mockx.dto.scene;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.Map;

@Data
@AllArgsConstructor
public class SceneView {
    private Long id;
    private Long endpointId;
    private String name;
    private Integer priority;
    private Map<String, Object> condition;
    private Map<String, Object> responsePayload;
    private LocalDateTime createdAt;
}
