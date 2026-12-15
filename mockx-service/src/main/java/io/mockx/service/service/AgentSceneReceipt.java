package io.mockx.service.service;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.Map;



@Data
@AllArgsConstructor
class AgentSceneReceipt {

    private Long id;
    private String name;
    private Integer priority;
    private Map<String, Object> condition;
}
