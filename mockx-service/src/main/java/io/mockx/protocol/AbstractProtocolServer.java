package io.mockx.protocol;

import io.mockx.entity.EndpointEntity;
import io.mockx.entity.SceneEntity;
import io.mockx.entity.ServerEntity;
import io.mockx.protocol.model.EndpointRegistry;
import io.mockx.protocol.log.RequestLogSink;
import io.mockx.protocol.response.EndpointResponseResolver;

import java.util.List;
import java.util.Map;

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
