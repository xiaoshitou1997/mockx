package io.mockx.dto.server;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class SceneExportView {
    private String name;
    private Integer priority;
    private Map<String, Object> condition;
    private Map<String, Object> responsePayload;
}
