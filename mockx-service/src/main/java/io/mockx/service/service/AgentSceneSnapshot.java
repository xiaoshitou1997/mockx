package io.mockx.service.service;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.Map;

/**
 * agent 视角的场景快照
 */
@Data
@AllArgsConstructor
class AgentSceneSnapshot {

    private Long id;
    private String name;
    private Integer priority;
    private Map<String, Object> condition;
    private Map<String, Object> responsePayload;
}
