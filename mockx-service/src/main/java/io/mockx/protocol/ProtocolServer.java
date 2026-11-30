package io.mockx.protocol;

import io.mockx.entity.EndpointEntity;
import io.mockx.entity.SceneEntity;
import io.mockx.protocol.log.RequestLogSink;
import io.mockx.protocol.response.EndpointResponseResolver;

import java.util.Collections;
import java.util.List;
import java.util.Map;

public interface ProtocolServer {

    void apply(List<EndpointEntity> endpoints, Map<Long, List<SceneEntity>> scenesByEndpointId);

    void setRequestLogSink(RequestLogSink requestLogSink);

    void setResponseResolver(EndpointResponseResolver responseResolver);

    void start() throws Exception;

    void stop();

    default List<Map<String, Object>> sessionsSnapshot() {
        return Collections.emptyList();
    }
}
