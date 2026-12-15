package io.mockx.service.service;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;
import java.util.Map;



@Data
@AllArgsConstructor
class AgentServerSnapshot {

    private Long serverId;
    private String name;
    private String protocol;
    private Integer port;
    private String status;
    private List<AgentEndpointSnapshot> endpoints;
}
