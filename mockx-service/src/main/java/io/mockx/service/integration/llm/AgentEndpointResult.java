package io.mockx.service.integration.llm;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.Map;


@Data
@AllArgsConstructor
public class AgentEndpointResult {
    private Long id;
    private String name;
    private Map<String, Object> route;
}
