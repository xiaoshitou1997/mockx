package io.mockx.service.service;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;
import java.util.Map;



@Data
@AllArgsConstructor
class AgentEndpointSnapshot {

    private Long id;
    private String name;
    private Map<String, Object> route;
    private List<AgentSceneSnapshot> scenes;
}
