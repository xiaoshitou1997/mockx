package io.mockx.dto.llm;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
@AllArgsConstructor
public class EndpointInfoResponse {
    private Long id;
    private String name;
    private Map<String, Object> route;
    private List<SceneInfoResponse> scenes;
}
