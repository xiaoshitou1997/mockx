package io.mockx.service;

import java.net.BindException;

import io.mockx.entity.EndpointEntity;
import io.mockx.entity.SceneEntity;
import io.mockx.entity.ServerEntity;
import io.mockx.enums.Protocol;
import io.mockx.enums.ServerStatus;
import io.mockx.exception.BizException;
import io.mockx.exception.ErrorCode;
import io.mockx.protocol.ProtocolServer;
import io.mockx.protocol.log.RequestLogSink;
import io.mockx.protocol.response.EndpointResponseResolver;
import io.mockx.repository.EndpointRepository;
import io.mockx.repository.SceneRepository;
import io.mockx.repository.ServerRepository;
import io.mockx.service.cache.ServerCacheManager;
import io.mockx.service.store.ServerStoreManager;

import java.util.HashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * 平台侧 ProtocolServer 注册表 + 运行编排：按 serverId 持有运行中的 ProtocolServer 实例，
 * 负责启停/重载、DB 状态同步与异常归一化。id 只活在平台层。
 */
@Component
public class ServerManager {

    private static final Logger log = LoggerFactory.getLogger(ServerManager.class);

    private final EndpointRepository endpointRepository;
    private final SceneRepository sceneRepository;
    private final ServerRepository serverRepository;
    private final RequestLogSink requestLogSink;
    private final EndpointResponseResolver responseResolver;
    private final ServerCacheManager serverCacheManager;
    private final ServerStoreManager serverStoreManager;
    private final ConcurrentMap<Long, ProtocolServer> runningServers = new ConcurrentHashMap<>();

    public ServerManager(EndpointRepository endpointRepository,
                         SceneRepository sceneRepository,
                         ServerRepository serverRepository,
                         RequestLogSink requestLogSink,
                         EndpointResponseResolver responseResolver,
                         ServerCacheManager serverCacheManager,
                         ServerStoreManager serverStoreManager) {
        this.endpointRepository = endpointRepository;
        this.sceneRepository = sceneRepository;
        this.serverRepository = serverRepository;
        this.requestLogSink = requestLogSink;
        this.responseResolver = responseResolver;
        this.serverCacheManager = serverCacheManager;
        this.serverStoreManager = serverStoreManager;
    }

    // 事务内读取 Endpoint/Scene（PostgreSQL 下 Map 字段为 @Lob/oid）；
    // ServerStartupInitializer 在启动恢复时无外层事务，必须在此开启。
    @Transactional
    public synchronized void start(ServerEntity server) {
        if (runningServers.containsKey(server.getId())) {
            return;
        }
        final Protocol protocol;
        try {
            protocol = server.getProtocol();
        } catch (IllegalArgumentException e) {
            throw BizException.ofArgs(ErrorCode.SERVER_START_FAILED, server.getProtocol().name());
        }
        ProtocolServer ps = null;
        try {
            serverRepository.updateStatus(server.getId(), ServerStatus.STARTING);
            ps = protocol.getPsClass().getConstructor(ServerEntity.class).newInstance(server);
            ps.setRequestLogSink(requestLogSink);
            ps.setResponseResolver(responseResolver);
            applyTo(server, ps);
            ps.start();
        } catch (BindException e) {
            serverRepository.updateStatus(server.getId(), ServerStatus.ERROR);
            throw BizException.ofArgs(ErrorCode.PORT_IN_USE, String.valueOf(server.getPort()));
        } catch (Exception e) {
            if (ps != null) {
                ps.stop();
            }
            serverRepository.updateStatus(server.getId(), ServerStatus.ERROR);
            log.error("Server 启动失败: id={}", server.getId(), e);
            throw BizException.ofArgs(ErrorCode.SERVER_START_FAILED, e.getMessage());
        }
        try {
            runningServers.put(server.getId(), ps);
            serverRepository.updateStatus(server.getId(), ServerStatus.RUNNING);
        } catch (Exception e) {
            ps.stop();
            serverRepository.updateStatus(server.getId(), ServerStatus.ERROR);
            log.error("Server 配置应用失败: id={}", server.getId(), e);
            throw BizException.ofArgs(ErrorCode.SERVER_START_FAILED, e.getMessage());
        }
    }

    public synchronized void stop(ServerEntity server) {
        ProtocolServer ps = runningServers.remove(server.getId());
        if (ps != null) {
            ps.stop();
        }
        serverRepository.updateStatus(server.getId(), ServerStatus.STOPPED);
        // 缓存清理是防御性动作：Redis 抖动不应使 stop/delete 整体失败（键有 TTL 兜底）
        try {
            serverCacheManager.clear(server.getId());
        } catch (Exception e) {
            log.warn("清理 Server {} 缓存失败，忽略：{}", server.getId(), e.getMessage());
        }
    }

    /**
     * Server 被删除时彻底移除其 cache 和 store（区别于 stop 仅 clear cache）。
     */
    public void destroyCache(long serverId) {
        try {
            serverCacheManager.evict(serverId);
            serverStoreManager.clear(serverId);
        } catch (Exception e) {
            log.warn("清理 Server {} 缓存/存储失败，忽略：{}", serverId, e.getMessage());
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public synchronized void restart(ServerEntity server) {
        stop(server);
        start(server);
    }

    /**
     * Endpoint / Scene 变更：仅应用业务运行快照，不重绑端口。
     * <p>
     * 注意：CoAP 和 gRPC 的方法/资源在 {@code start()} 时注册，新增 Endpoint 仍需手动 stop→start，
     * 但已有 Endpoint 的 Scene 变更（条件、响应体、故障注入等）可热更新。
     */
    // 独立只读事务：apply 由 Service 的 afterCommit 回调触发，此时无活动事务；
    // PostgreSQL 下 Endpoint/Scene 的 Map 字段为 @Lob（oid），读取要求非 auto-commit 连接。
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public synchronized void apply(ServerEntity server) {
        ProtocolServer ps = runningServers.get(server.getId());
        if (ps != null) {
            applyTo(server, ps);
        }
    }

    public synchronized boolean isRunning(long serverId) {
        return runningServers.containsKey(serverId);
    }

    public synchronized ProtocolServer get(long serverId) {
        return runningServers.get(serverId);
    }

    /**
     * 停掉某用户名下所有运行中的 Server（用户禁用时调用）。
     */
    public synchronized void stopAllOfUser(Long userId) {
        List<ServerEntity> servers = serverRepository.findByOwnerUserIdAndStatus(userId, ServerStatus.RUNNING);
        for (ServerEntity server : servers) {
            try {
                stop(server);
            } catch (Exception e) {
                log.warn("停止用户 Server 失败: id={}", server.getId(), e);
            }
        }
    }

    /**
     * 停掉某 Workspace 下所有运行中的 Server（删除 Workspace 前调用）。
     */
    public synchronized void stopAllInWorkspace(Long workspaceId) {
        List<ServerEntity> servers = serverRepository.findByUserAndStatus(workspaceId, ServerStatus.RUNNING);
        for (ServerEntity server : servers) {
            try {
                stop(server);
            } catch (Exception e) {
                log.warn("停止 Workspace Server 失败: id={}", server.getId(), e);
            }
        }
    }

    private void applyTo(ServerEntity server, ProtocolServer protocolServer) {
        List<EndpointEntity> endpoints = endpointRepository.findByServerIdOrderByIdDesc(server.getId());
        Map<Long, List<SceneEntity>> scenesByEndpointId = new HashMap<>();
        for (EndpointEntity endpoint : endpoints) {
            scenesByEndpointId.put(endpoint.getId(), sceneRepository.findByEndpointIdOrderByIdAsc(endpoint.getId()));
        }
        protocolServer.apply(endpoints, scenesByEndpointId);
    }

}
