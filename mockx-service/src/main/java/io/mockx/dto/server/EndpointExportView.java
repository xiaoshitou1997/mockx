package io.mockx.dto.server;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class EndpointExportView {
    private String name;
    private Map<String, Object> route;
    private Map<String, Object> requestSchema;
    private Map<String, Object> responseSchema;
    private String responseMode;
    private String scriptLanguage;
    private String scriptContent;
    private List<SceneExportView> scenes;
}
