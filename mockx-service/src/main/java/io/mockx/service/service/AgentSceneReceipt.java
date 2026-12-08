package io.mockx.service.service;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.Map;

/**
 * create/update scene 工具回执
 */
@Data
@AllArgsConstructor
class AgentSceneReceipt {

    private Long id;
    private String name;
    private Integer priority;
    private Map<String, Object> condition;
}
