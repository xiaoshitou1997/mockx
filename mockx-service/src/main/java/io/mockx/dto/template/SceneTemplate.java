package io.mockx.dto.template;

import lombok.Data;

import java.util.Map;

@Data
public class SceneTemplate {
    private String name;
    private Integer sortOrder;
    private Integer priority;
    private Map<String, Object> condition;
    private Map<String, Object> responsePayload;
}
