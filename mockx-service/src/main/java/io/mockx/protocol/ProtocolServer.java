package io.mockx.protocol;

import io.mockx.entity.EndpointEntity;
import io.mockx.entity.SceneEntity;
import io.mockx.protocol.log.RequestLogSink;
import io.mockx.protocol.response.EndpointResponseResolver;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 运行中的协议服务实例。
 * start/stop 只管理协议监听资源；业务快照通过 apply 注入,服务可空业务启动。
 */
public interface ProtocolServer {

    /**
     * 应用新的 Endpoint/Scene 配置，后续新进入的业务请求必须使用新配置。
     */
    void apply(List<EndpointEntity> endpoints, Map<Long, List<SceneEntity>> scenesByEndpointId);

    void setRequestLogSink(RequestLogSink requestLogSink);

    void setResponseResolver(EndpointResponseResolver responseResolver);

    /**
     * 绑定端口并启动协议服务。
     */
    void start() throws Exception;

    void stop();

    /**
     * 当前活会话快照(通用数据源,供管理面板消费)。
     * 无会话语义的协议(HTTP/SNMP/CoAP/RADIUS)保持默认空实现。
     */
    default List<Map<String, Object>> sessionsSnapshot() {
        return Collections.emptyList();
    }
}
