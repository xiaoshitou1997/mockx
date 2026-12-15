package io.mockx.service.service;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.Map;



@Data
@AllArgsConstructor
class AgentEndpointReceipt {

    private Long id;
    private String name;
    private Map<String, Object> route;
}
