package io.mockx.dto.llm;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.Map;

@Data
@AllArgsConstructor
public class SceneInfoView {
    private Long id;
    private String name;
    private Integer priority;
    private Map<String, Object> condition;
    private Map<String, Object> responsePayload;
}
