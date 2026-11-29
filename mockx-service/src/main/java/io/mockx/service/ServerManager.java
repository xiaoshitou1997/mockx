package io.mockx.service;

import java.net.BindException;

import io.mockx.entity.EndpointEntity;
import io.mockx.entity.SceneEntity;
import io.mockx.entity.ServerEntity;
import io.mockx.enums.Protocol;
import io.mockx.enums.ServerStatus;
import io.mockx.common.error.ServiceException;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.protocol.ProtocolServer;
import io.mockx.protocol.log.RequestLogSink;
import io.mockx.protocol.response.EndpointResponseResolver;
import io.mockx.repository.EndpointRepository;
import io.mockx.repository.SceneRepository;
import io.mockx.repository.ServerRepository;
import io.mockx.service.cache.ServerCacheManager;
import io.mockx.service.store.ServerStoreManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Platform-side ProtocolServer registry + run orchestration: holds running ProtocolServer instances keyed by serverId,
 * responsible for start/stop/reload, DB state synchronization, and exception normalization. Ids live only at the platform layer.
 */
@Component
public class ServerManager {

    private static final Logger log = LoggerFactory.getLogger(ServerManager.class);

    private final EndpointRepository endpointRepository;
    private final SceneRepository sceneRepository;
    private final ServerRepository serverRepository;
    private final ServerStatusStore serverStatusStore;
    private final RequestLogSink requestLogSink;
    private final EndpointResponseResolver responseResolver;
    private final ServerCacheManager serverCacheManager;
    private final ServerStoreManager serverStoreManager;
    private final ConcurrentMap<Long, ProtocolServer> runningServers = new ConcurrentHashMap<>();

    public ServerManager(EndpointRepository endpointRepository,
                         SceneRepository sceneRepository,
                         ServerRepository serverRepository,
                         ServerStatusStore serverStatusStore,
                         RequestLogSink requestLogSink,
                         EndpointResponseResolver responseResolver,
                         ServerCacheManager serverCacheManager,
                         ServerStoreManager serverStoreManager) {
        this.endpointRepository = endpointRepository;
        this.sceneRepository = sceneRepository;
        this.serverRepository = serverRepository;
        this.serverStatusStore = serverStatusStore;
        this.requestLogSink = requestLogSink;
        this.responseResolver = responseResolver;
        this.serverCacheManager = serverCacheManager;
        this.serverStoreManager = serverStoreManager;
    }

    // Transaction boundary: state writes go through ServerStatusStore's independent short transactions; Netty bind and endpoint assembly run outside transactions,
    // ServerStartupInitializer has no outer transaction during startup recovery, and this method does not rely on the caller's transaction.
    public synchronized void start(ServerEntity server) {
        if (runningServers.containsKey(server.getId())) {
            return;
        }
        final Protocol protocol;
        try {
            protocol = server.getProtocol();
        } catch (IllegalArgumentException e) {
            throw new ServiceException(MockxErrorCodeEnum.SERVER_START_FAILED, server.getProtocol().name());
        }
        ProtocolServer ps = null;
        try {
            serverStatusStore.update(server.getId(), ServerStatus.STARTING);
            ps = protocol.getPsClass().getConstructor(ServerEntity.class).newInstance(server);
            ps.setRequestLogSink(requestLogSink);
            ps.setResponseResolver(responseResolver);
            applyTo(server, ps);
            ps.start();
            runningServers.put(server.getId(), ps);
            serverStatusStore.update(server.getId(), ServerStatus.RUNNING);
        } catch (BindException e) {
            if (ps != null) {
                ps.stop();
            }
            serverStatusStore.update(server.getId(), ServerStatus.ERROR);
            throw new ServiceException(MockxErrorCodeEnum.PORT_IN_USE, String.valueOf(server.getPort()));
        } catch (Exception e) {
            if (ps != null) {
                ps.stop();
            }
            serverStatusStore.update(server.getId(), ServerStatus.ERROR);
            log.error("Server start failed: id={}", server.getId(), e);
            throw new ServiceException(MockxErrorCodeEnum.SERVER_START_FAILED, e.getMessage());
        }
    }

    public synchronized void stop(ServerEntity server) {
        ProtocolServer ps = runningServers.remove(server.getId());
        if (ps != null) {
            ps.stop();
        }
        serverStatusStore.update(server.getId(), ServerStatus.STOPPED);
        // Cache cleanup is a defensive action: Redis flakiness must not fail stop/delete overall (keys have TTL as a fallback)
        try {
            serverCacheManager.clear(server.getId());
        } catch (Exception e) {
            log.warn("Failed to clean cache of server {}, ignored: {}", server.getId(), e.getMessage());
        }
    }

    /**
     * When a Server is deleted, fully removes its cache and store (unlike stop, which only clears the cache).
     */
    public void destroyCache(long serverId) {
        try {
            serverCacheManager.evict(serverId);
            serverStoreManager.clear(serverId);
        } catch (Exception e) {
            log.warn("Failed to clean cache/store of server {}, ignored: {}", serverId, e.getMessage());
        }
    }

    public synchronized void restart(ServerEntity server) {
        stop(server);
        start(server);
    }

    /**
     * Endpoint / Scene changes: only applies the business runtime snapshot, without rebinding the port.
     * <p>
     * Note: CoAP and gRPC methods/resources are registered at {@code start()} time, so adding a new Endpoint still requires a manual stop→start,
     * but Scene changes on existing Endpoints (conditions, response bodies, fault injection, etc.) can be hot-updated.
     */
    // Independent read-only transaction: apply is triggered by the Service's afterCommit callback, when no active transaction exists; REQUIRES_NEW guarantees the read has a clear transaction boundary.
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
     * Stops all running Servers owned by a user (called when the user is disabled).
     */
    public synchronized void stopAllOfUser(Long userId) {
        List<ServerEntity> servers = serverRepository.findByOwnerUserIdAndStatus(userId, ServerStatus.RUNNING);
        for (ServerEntity server : servers) {
            try {
                stop(server);
            } catch (Exception e) {
                log.warn("Failed to stop user server: id={}", server.getId(), e);
            }
        }
    }

    /**
     * Stops all running Servers under a Workspace (called before deleting the Workspace).
     */
    public synchronized void stopAllInWorkspace(Long workspaceId) {
        List<ServerEntity> servers = serverRepository.findByUserAndStatus(workspaceId, ServerStatus.RUNNING);
        for (ServerEntity server : servers) {
            try {
                stop(server);
            } catch (Exception e) {
                log.warn("Failed to stop workspace server: id={}", server.getId(), e);
            }
        }
    }

    private void applyTo(ServerEntity server, ProtocolServer protocolServer) {
        List<EndpointEntity> endpoints = endpointRepository.findByServerIdOrderByIdDesc(server.getId());
        Map<Long, List<SceneEntity>> scenesByEndpointId = new HashMap<>();
        if (!endpoints.isEmpty()) {
            // One IN batch query for scenes, replacing per-endpoint single queries in a loop (N+1)
            List<Long> endpointIds = endpoints.stream().map(EndpointEntity::getId).collect(Collectors.toList());
            for (SceneEntity scene : sceneRepository.findByEndpointIdInOrderByIdAsc(endpointIds)) {
                scenesByEndpointId.computeIfAbsent(scene.getEndpointId(), key -> new ArrayList<>()).add(scene);
            }
        }
        protocolServer.apply(endpoints, scenesByEndpointId);
    }

}
