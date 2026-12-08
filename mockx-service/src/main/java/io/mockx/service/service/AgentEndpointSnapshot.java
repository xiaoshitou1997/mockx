package io.mockx.service.service;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * agent 视角的端点快照
 */
@Data
@AllArgsConstructor
class AgentEndpointSnapshot {

    private Long id;
    private String name;
    private Map<String, Object> route;
    private List<AgentSceneSnapshot> scenes;
}
