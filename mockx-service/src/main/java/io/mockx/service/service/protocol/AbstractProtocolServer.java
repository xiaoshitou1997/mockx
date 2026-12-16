package io.mockx.service.service.protocol;

import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.entity.SceneEntity;
import io.mockx.service.entity.ServerEntity;
import io.mockx.service.service.protocol.model.EndpointRegistry;
import io.mockx.service.service.protocol.log.RequestLogSink;
import io.mockx.service.service.protocol.resolution.EndpointResponseResolver;

import java.util.List;
import java.util.Map;

import io.mockx.service.service.protocol.ProtocolServer;

public abstract class AbstractProtocolServer implements ProtocolServer {

    protected final ServerEntity server;
    protected final EndpointRegistry endpointRegistry = new EndpointRegistry();
    protected volatile RequestLogSink requestLogSink = RequestLogSink.NOOP;
    protected volatile EndpointResponseResolver responseResolver = EndpointResponseResolver.SCENE_ONLY;

    protected AbstractProtocolServer(ServerEntity server) {
        this.server = server;
    }

    @Override
    public void apply(List<EndpointEntity> endpoints, Map<Long, List<SceneEntity>> scenesByEndpointId) {
        endpointRegistry.replace(endpoints, scenesByEndpointId);
    }

    @Override
    public void setRequestLogSink(RequestLogSink requestLogSink) {
        this.requestLogSink = requestLogSink == null ? RequestLogSink.NOOP : requestLogSink;
    }

    @Override
    public void setResponseResolver(EndpointResponseResolver responseResolver) {
        this.responseResolver = responseResolver == null ? EndpointResponseResolver.SCENE_ONLY : responseResolver;
    }

}
