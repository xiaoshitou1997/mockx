package io.mockx.service.service;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * get_server_info 工具回执：agent 视角的服务器快照（含端点与场景）
 */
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
