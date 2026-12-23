package io.mockx.service.service;
import io.mockx.common.error.Asserts;

import java.net.BindException;

import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.entity.SceneEntity;
import io.mockx.service.entity.ServerEntity;
import io.mockx.service.entity.enums.ProtocolEnum;
import io.mockx.service.entity.enums.ServerStatusEnum;
import io.mockx.common.error.ServiceException;
import io.mockx.service.service.protocol.ProtocolServer;
import io.mockx.service.service.protocol.coap.CoapProtocolServer;
import io.mockx.service.service.protocol.diameter.DiameterProtocolServer;
import io.mockx.service.service.protocol.diameter.codec.AvpDictionary;
import io.mockx.service.service.protocol.diameter.codec.DiameterCodec;
import io.mockx.service.service.protocol.http.HttpProtocolServer;
import io.mockx.service.service.protocol.ldap.LdapProtocolServer;
import io.mockx.service.service.protocol.radius.RadiusProtocolServer;
import io.mockx.service.service.protocol.smpp.SmppProtocolServer;
import io.mockx.service.service.protocol.snmp.SnmpProtocolServer;
import io.mockx.service.service.protocol.websocket.WebSocketProtocolServer;
import io.mockx.service.service.protocol.log.RequestLogSink;
import io.mockx.service.service.protocol.resolution.EndpointResponseResolver;
import io.mockx.service.repository.EndpointRepository;
import io.mockx.service.repository.SceneRepository;
import io.mockx.service.repository.ServerRepository;
import io.mockx.service.repository.WorkspaceMemberRepository;
import io.mockx.service.repository.WorkspaceRepository;
import io.mockx.service.service.protocol.cache.ServerCacheRegistry;
import io.mockx.service.service.protocol.store.ServerStoreRegistry;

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
import io.mockx.service.exception.ServerErrorCodeEnum;
import io.mockx.service.service.protocol.cache.ServerCacheRegistry;

import io.mockx.service.service.ServerStatusStore;
import io.mockx.service.service.protocol.store.ServerStoreRegistry;

@Component
public class ServerManager {

    private static final Logger log = LoggerFactory.getLogger(ServerManager.class);

    private final EndpointRepository endpointRepository;
    private final SceneRepository sceneRepository;
    private final ServerRepository serverRepository;
    private final ServerStatusStore serverStatusStore;
    private final RequestLogSink requestLogSink;
    private final EndpointResponseResolver responseResolver;
    private final ServerCacheRegistry serverCacheRegistry;
    private final ServerStoreRegistry serverStoreRegistry;
    private final WorkspaceRepository workspaceRepository;
    private final WorkspaceMemberRepository workspaceMemberRepository;
    private final AvpDictionary avpDictionary;
    private final ConcurrentMap<Long, ProtocolServer> runningServers = new ConcurrentHashMap<>();

    public ServerManager(EndpointRepository endpointRepository,
                         WorkspaceRepository workspaceRepository,
                         WorkspaceMemberRepository workspaceMemberRepository,
                         SceneRepository sceneRepository,
                         ServerRepository serverRepository,
                         ServerStatusStore serverStatusStore,
                         RequestLogSink requestLogSink,
                         EndpointResponseResolver responseResolver,
                         ServerCacheRegistry serverCacheRegistry,
                         ServerStoreRegistry serverStoreRegistry,
                         AvpDictionary avpDictionary) {
        this.endpointRepository = endpointRepository;
        this.sceneRepository = sceneRepository;
        this.serverRepository = serverRepository;
        this.serverStatusStore = serverStatusStore;
        this.requestLogSink = requestLogSink;
        this.responseResolver = responseResolver;
        this.serverCacheRegistry = serverCacheRegistry;
        this.serverStoreRegistry = serverStoreRegistry;
        this.avpDictionary = avpDictionary;
        this.workspaceRepository = workspaceRepository;
        this.workspaceMemberRepository = workspaceMemberRepository;
    }

    public synchronized void start(ServerEntity server) {
        if (runningServers.containsKey(server.getId())) {
            return;
        }
        final ProtocolEnum protocol;
        try {
            protocol = server.getProtocol();
        } catch (IllegalArgumentException e) {
            throw Asserts.fail(ServerErrorCodeEnum.SERVER_START_FAILED, server.getProtocol().name());
        }
        ProtocolServer ps = null;
        try {
            serverStatusStore.update(server.getId(), ServerStatusEnum.STARTING);
            ps = createProtocolServer(protocol, server);
            ps.setRequestLogSink(requestLogSink);
            ps.setResponseResolver(responseResolver);
            applyTo(server, ps);
            ps.start();
            runningServers.put(server.getId(), ps);
            serverStatusStore.update(server.getId(), ServerStatusEnum.RUNNING);
        } catch (BindException e) {
            if (ps != null) {
                ps.stop();
            }
            serverStatusStore.update(server.getId(), ServerStatusEnum.ERROR);
            throw Asserts.fail(ServerErrorCodeEnum.SERVER_PORT_BIND_FAILED, String.valueOf(server.getPort()));
        } catch (Exception e) {
            if (ps != null) {
                ps.stop();
            }
            serverStatusStore.update(server.getId(), ServerStatusEnum.ERROR);
            log.error("Server start failed: id={}", server.getId(), e);
            throw Asserts.fail(ServerErrorCodeEnum.SERVER_START_FAILED, String.valueOf(server.getId()));
        }
    }

    private ProtocolServer createProtocolServer(ProtocolEnum protocol, ServerEntity server) {
        return switch (protocol) {
            case HTTP -> new HttpProtocolServer(server);
            case SNMP -> new SnmpProtocolServer(server);
            case DIAMETER -> new DiameterProtocolServer(server, new DiameterCodec(avpDictionary));
            case COAP -> new CoapProtocolServer(server);
            case WEBSOCKET -> new WebSocketProtocolServer(server);
            case SMPP -> new SmppProtocolServer(server);
            case LDAP -> new LdapProtocolServer(server);
            case RADIUS -> new RadiusProtocolServer(server);
        };
    }

    public synchronized void stop(ServerEntity server) {
        ProtocolServer ps = runningServers.remove(server.getId());
        if (ps != null) {
            ps.stop();
        }
        serverStatusStore.update(server.getId(), ServerStatusEnum.STOPPED);
        try {
            serverCacheRegistry.clear(server.getId());
        } catch (Exception e) {
            log.warn("Failed to clean cache of server {}, ignored: {}", server.getId(), e.getMessage());
        }
    }

    public void destroyCache(long serverId) {
        try {
            serverCacheRegistry.evict(serverId);
            serverStoreRegistry.clear(serverId);
        } catch (Exception e) {
            log.warn("Failed to clean cache/store of server {}, ignored: {}", serverId, e.getMessage());
        }
    }

    public synchronized void restart(ServerEntity server) {
        stop(server);
        start(server);
    }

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

    /** 禁用用户停服（V35 归属收敛后）：经 workspace 链推导——名下工作区（owner+成员）内的运行服全停。 */
    public synchronized void stopAllOfUser(Long userId) {
        java.util.Set<Long> workspaceIds = new java.util.HashSet<>();
        workspaceRepository.findByUserId(userId).forEach(w -> workspaceIds.add(w.getId()));
        workspaceMemberRepository.findByUserId(userId).forEach(m -> workspaceIds.add(m.getWorkspaceId()));
        if (workspaceIds.isEmpty()) {
            return;
        }
        List<ServerEntity> servers = serverRepository.findByWorkspaceIdInAndStatus(workspaceIds, ServerStatusEnum.RUNNING,
                org.springframework.data.domain.PageRequest.of(0, ServerRepository.MAX_SERVER_ROWS));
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
            List<Long> endpointIds = endpoints.stream().map(EndpointEntity::getId).collect(Collectors.toList());
            for (SceneEntity scene : sceneRepository.findByEndpointIdInOrderByIdAsc(endpointIds)) {
                scenesByEndpointId.computeIfAbsent(scene.getEndpointId(), key -> new ArrayList<>()).add(scene);
            }
        }
        protocolServer.apply(endpoints, scenesByEndpointId);
    }

}
