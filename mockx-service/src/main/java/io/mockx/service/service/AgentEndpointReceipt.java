package io.mockx.service.service;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.Map;

/**
 * create/update endpoint 工具回执
 */
@Data
@AllArgsConstructor
class AgentEndpointReceipt {

    private Long id;
    private String name;
    private Map<String, Object> route;
}
