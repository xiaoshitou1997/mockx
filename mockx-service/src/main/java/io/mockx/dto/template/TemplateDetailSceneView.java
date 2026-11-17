package io.mockx.dto.template;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.Map;

@Data
@AllArgsConstructor
public class TemplateDetailSceneView {
    private Long id;
    private String name;
    private Integer sortOrder;
    private Integer priority;
    private Map<String, Object> condition;
    private Map<String, Object> responsePayload;
}
