package io.mockx.dto.template;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
@AllArgsConstructor
public class TemplateDetailEndpointView {
    private Long id;
    private String name;
    private Integer sortOrder;
    private Map<String, Object> route;
    private Map<String, Object> requestSchema;
    private Map<String, Object> responseSchema;
    private String responseMode;
    private String scriptLanguage;
    private String scriptContent;
    private List<TemplateDetailSceneView> scenes;
}
