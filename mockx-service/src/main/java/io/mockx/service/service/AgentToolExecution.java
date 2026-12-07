package io.mockx.service.service;

import java.util.Map;


public record AgentToolExecution(String functionName, Map<String, Object> arguments, Long serverId,
                                 Long scopedEndpointId) {
}
