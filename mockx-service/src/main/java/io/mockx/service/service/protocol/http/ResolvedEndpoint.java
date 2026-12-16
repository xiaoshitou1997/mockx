package io.mockx.service.service.protocol.http;

import io.mockx.service.entity.EndpointEntity;

import java.util.Map;


public class ResolvedEndpoint {

    private final EndpointEntity endpoint;
    private final Map<String, String> pathVariables;

    public ResolvedEndpoint(EndpointEntity endpoint, Map<String, String> pathVariables) {
        this.endpoint = endpoint;
        this.pathVariables = pathVariables;
    }

    public EndpointEntity getEndpoint() {
        return endpoint;
    }

    public Map<String, String> getPathVariables() {
        return pathVariables;
    }
}
