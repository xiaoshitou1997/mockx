package io.mockx.service.response.llm;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;
import java.util.Map;
import io.mockx.service.response.llm.EndpointInfoResponse;


@Data
@AllArgsConstructor
public class ServerInfoResponse {
    private Long serverId;
    private String name;
    private String protocol;
    private Integer port;
    private String status;
    private List<EndpointInfoResponse> endpoints;
}
