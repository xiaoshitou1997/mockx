package io.mockx.dto.llm;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
@AllArgsConstructor
public class EndpointInfoView {
    private Long id;
    private String name;
    private Map<String, Object> route;
    private List<SceneInfoView> scenes;
}
