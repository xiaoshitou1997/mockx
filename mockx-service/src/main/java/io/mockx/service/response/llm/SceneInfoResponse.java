package io.mockx.service.response.llm;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.Map;


@Data
@AllArgsConstructor
public class SceneInfoResponse {
    private Long id;
    private String name;
    private Integer priority;
    private Map<String, Object> condition;
    private Map<String, Object> responsePayload;
}
