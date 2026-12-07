package io.mockx.service.integration.llm;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.Map;


@Data
@AllArgsConstructor
public class AgentSceneResult {
    private Long id;
    private String name;
    private Integer priority;
    private Map<String, Object> condition;
}
