package io.mockx.service.service;


import io.mockx.service.response.server.ImportServerResponse;
import io.mockx.service.response.server.CloneServerResponse;
import io.mockx.service.response.server.GetServerResponse;
import io.mockx.service.response.server.UpdateServerResponse;
import io.mockx.service.response.server.CreateServerResponse;
import io.mockx.service.enums.ProtocolEnum;
import io.mockx.common.util.PageUtils;
import io.mockx.service.enums.AuditActionEnum;
import io.mockx.service.enums.AuditResourceTypeEnum;
import io.mockx.service.enums.DiagnosticActionEnum;
import io.mockx.service.enums.DiagnosticSeverityEnum;
import io.mockx.service.enums.RuntimeServerStatusEnum;
import io.mockx.service.enums.ServerDiagnosticCodeEnum;
import io.mockx.service.enums.ServerEnvironmentEnum;
import io.mockx.service.enums.ServerLimitationEnum;
import io.mockx.service.enums.ServerStatusEnum;
import io.mockx.common.error.ServiceException;
import io.mockx.common.error.Asserts;
import io.mockx.service.response.server.ExportServerResponse;
import io.mockx.service.response.server.ExportedServerConfig;
import io.mockx.service.response.server.ServerDiagnosticResponse;
import io.mockx.service.response.server.GetServerHealthResponse;
import io.mockx.service.response.server.EndpointExportResponse;
import io.mockx.service.response.server.SceneExportResponse;
import io.mockx.common.web.Page;
import io.mockx.service.response.server.GetServerConnectionResponse;
import io.mockx.service.request.server.CreateServerRequest;
import io.mockx.service.response.server.ListServerResponseItem;
import io.mockx.service.request.server.UpdateServerRequest;
import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.entity.SceneEntity;
import io.mockx.service.entity.ServerEntity;
import io.mockx.service.entity.UserEntity;
import io.mockx.service.enums.ResponseModeEnum;
import io.mockx.service.repository.AttachmentRepository;
import io.mockx.service.repository.EndpointRepository;
import io.mockx.service.repository.SceneRepository;
import io.mockx.service.repository.ServerRepository;
import io.mockx.service.repository.UserRepository;
import io.mockx.service.security.SecurityUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.JpaSort;
import org.springframework.stereotype.Service;
import org.springframework.context.annotation.Lazy;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Collections;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import io.mockx.service.exception.EndpointErrorCodeEnum;
import io.mockx.service.exception.ServerErrorCodeEnum;
import io.mockx.service.exception.WorkspaceErrorCodeEnum;
import io.mockx.service.service.AiDataCleanupService;
import io.mockx.service.service.AuditLogService;
import io.mockx.service.service.ServerManager;
import io.mockx.service.service.ServerPageQuery;

import io.mockx.service.service.WorkspaceService;

@Service
public class ServerService {

    private static final Set<String> SORTABLE_COLUMNS = Set.of("name", "protocol", "status");

    private static final String DEFAULT_SORT_COLUMN = "created_at";

    private static final int DEFAULT_PORT = 8080;

    private static final int PREFERRED_PORT_SCAN_RANGE = 100;

    private static final int FALLBACK_PORT_SCAN_START = 9000;
    private static final int FALLBACK_PORT_SCAN_END = 10000;

    private final ServerRepository serverRepository;
    private final EndpointRepository endpointRepository;
    private final SceneRepository sceneRepository;
    private final UserRepository userRepository;
    private final ServerManager serverManager;
    private final WorkspaceService workspaceService;
    private final AuditLogService auditLogService;
    private final AttachmentRepository attachmentRepository;
    private final AiDataCleanupService aiDataCleanupService;

    public ServerService(ServerRepository serverRepository,
                         EndpointRepository endpointRepository,
                         SceneRepository sceneRepository,
                         UserRepository userRepository,
                         @Lazy ServerManager serverManager,
                         @Lazy WorkspaceService workspaceService,
                         @Lazy AuditLogService auditLogService,
                         @Lazy AttachmentRepository attachmentRepository,
                         AiDataCleanupService aiDataCleanupService) {
        this.serverRepository = serverRepository;
        this.endpointRepository = endpointRepository;
        this.sceneRepository = sceneRepository;
        this.userRepository = userRepository;
        this.serverManager = serverManager;
        this.workspaceService = workspaceService;
        this.auditLogService = auditLogService;
        this.attachmentRepository = attachmentRepository;
        this.aiDataCleanupService = aiDataCleanupService;
    }

    @Transactional(readOnly = true)
    public ServerEntity getOrThrow(Long id) {
        ServerEntity server = Asserts.notNull(serverRepository.findById(id).orElse(null),
                ServerErrorCodeEnum.SERVER_NOT_FOUND);
        if (workspaceService != null && server.getWorkspaceId() != null) {
            workspaceService.requireRead(server.getWorkspaceId());
        } else {
            Asserts.isTrue(SecurityUtils.isAdmin() || SecurityUtils.currentUserId().equals(server.getUserId()),
                    ServerErrorCodeEnum.SERVER_FORBIDDEN);
        }
        return server;
    }

    @Transactional(readOnly = true)
    public ServerEntity getWritableOrThrow(Long id) {
        ServerEntity server = getOrThrow(id);
        if (workspaceService != null && server.getWorkspaceId() != null) {
            workspaceService.requireWrite(server.getWorkspaceId());
        }
        return server;
    }

    @Transactional(readOnly = true)
    public Map<Long, String> resolveNamesByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, String> names = new HashMap<>();
        for (ServerRepository.ServerNameView view : serverRepository.findNamesByIds(ids)) {
            names.put(view.getId(), view.getName());
        }
        return names;
    }

    @Transactional
    public CreateServerResponse create(Long workspaceId, CreateServerRequest request) {
        Asserts.isTrue(workspaceId != null, WorkspaceErrorCodeEnum.WORKSPACE_REQUIRED);
        workspaceService.requireWrite(workspaceId);
        long userId = SecurityUtils.currentUserId();
        ensureNameAvailable(workspaceId, request.getName(), null);
        ensurePortAvailable(request.getPort(), null);
        Asserts.isTrue(!request.isTlsEnabled() || (StringUtils.isNotBlank(request.getCertPem())
                        && StringUtils.isNotBlank(request.getKeyPem())),
                ServerErrorCodeEnum.TLS_REQUIRES_CERT);
        ServerEntity server = new ServerEntity();
        server.setName(request.getName());
        server.setDescription(StringUtils.trimToNull(request.getDescription()));
        server.setEnvironment(request.getEnvironment() == null ? ServerEnvironmentEnum.DEVELOPMENT : request.getEnvironment());
        server.setTags(normalizeTags(request.getTags()));
        server.setProtocol(request.getProtocol());
        server.setHost(normalizeHost(request.getHost()));
        server.setPort(request.getPort());
        server.setTlsEnabled(request.isTlsEnabled());
        server.setCertPem(request.getCertPem());
        server.setKeyPem(request.getKeyPem());
        server.setStatus(ServerStatusEnum.STOPPED);
        server.setUserId(userId);
        server.setWorkspaceId(workspaceId);
        serverRepository.save(server);
        audit(server, AuditActionEnum.CREATE);
        return new CreateServerResponse(server.getId(), server.getName(), server.getDescription(), server.getEnvironment(), server.getTags(), server.getProtocol(), server.getHost(), server.getPort(), Boolean.TRUE.equals(server.getTlsEnabled()), !StringUtils.isBlank(server.getCertPem()) && !StringUtils.isBlank(server.getKeyPem()), server.getStatus(), Boolean.TRUE.equals(server.getRestartRequired()), server.getUserId(), null, server.getCreatedAt());
    }

    @Transactional
    public UpdateServerResponse update(Long id, UpdateServerRequest request) {
        ServerEntity server = getWritableOrThrow(id);
        boolean running = server.getStatus() == ServerStatusEnum.RUNNING;
        boolean restartRequired = false;

        if (request.getHost() != null) {
            String host = normalizeHost(request.getHost());
            restartRequired |= running && !Objects.equals(host, server.getHost());
            server.setHost(host);
        }
        if (request.getPort() != null && !request.getPort().equals(server.getPort())) {
            ensurePortAvailable(request.getPort(), id);
            restartRequired |= running;
            server.setPort(request.getPort());
        }
        if (request.getProtocol() != null) {
            restartRequired |= running && request.getProtocol() != server.getProtocol();
            server.setProtocol(request.getProtocol());
        }
        ensureNameAvailable(server.getWorkspaceId(), request.getName(), id);
        server.setName(request.getName());
        server.setDescription(StringUtils.trimToNull(request.getDescription()));
        server.setEnvironment(request.getEnvironment());
        server.setTags(normalizeTags(request.getTags()));
        restartRequired |= applyTlsChanges(server, request, running);
        Asserts.isTrue(!Boolean.TRUE.equals(server.getTlsEnabled())
                        || (StringUtils.isNotBlank(server.getCertPem()) && StringUtils.isNotBlank(server.getKeyPem())),
                ServerErrorCodeEnum.TLS_REQUIRES_CERT);
        serverRepository.save(server);
        audit(server, AuditActionEnum.UPDATE);
        if (restartRequired) {
            afterCommit(() -> serverManager.restart(server));
        }
        return new UpdateServerResponse(server.getId(), server.getName(), server.getDescription(), server.getEnvironment(), server.getTags(), server.getProtocol(), server.getHost(), server.getPort(), Boolean.TRUE.equals(server.getTlsEnabled()), !StringUtils.isBlank(server.getCertPem()) && !StringUtils.isBlank(server.getKeyPem()), server.getStatus(), Boolean.TRUE.equals(server.getRestartRequired()), server.getUserId(), null, server.getCreatedAt());
    }

    private boolean applyTlsChanges(ServerEntity server, UpdateServerRequest request, boolean running) {
        boolean restartRequired = false;
        if (request.getTlsEnabled() != null) {
            restartRequired |= running && !Objects.equals(request.getTlsEnabled(), server.getTlsEnabled());
            server.setTlsEnabled(request.getTlsEnabled());
        }
        if (request.getCertPem() != null) {
            restartRequired |= running && !Objects.equals(request.getCertPem(), server.getCertPem());
            server.setCertPem(request.getCertPem());
        }
        if (request.getKeyPem() != null) {
            restartRequired |= running && !Objects.equals(request.getKeyPem(), server.getKeyPem());
            server.setKeyPem(request.getKeyPem());
        }
        return restartRequired;
    }

    @Transactional
    public void start(Long id) {
        ServerEntity server = getWritableOrThrow(id);
        if (server.getStatus() == ServerStatusEnum.RUNNING && serverManager.isRunning(id)) {
            return;
        }
        serverRepository.updateRestartRequired(id, false);
        audit(server, AuditActionEnum.START);
        afterCommit(() -> serverManager.start(server));
    }

    @Transactional
    public void stop(Long id) {
        ServerEntity server = getWritableOrThrow(id);
        serverRepository.updateRestartRequired(id, false);
        audit(server, AuditActionEnum.STOP);
        afterCommit(() -> serverManager.stop(server));
    }

    @Transactional
    public void restart(Long id) {
        ServerEntity server = getWritableOrThrow(id);
        serverRepository.updateRestartRequired(id, false);
        audit(server, AuditActionEnum.RESTART);
        afterCommit(() -> serverManager.restart(server));
    }

    @Transactional
    public void delete(Long id) {
        ServerEntity server = getWritableOrThrow(id);
        boolean wasRunning = server.getStatus() == ServerStatusEnum.RUNNING;
        audit(server, AuditActionEnum.DELETE);
        List<Long> endpointIds = endpointRepository.findByServerIdOrderByIdDesc(id).stream()
                .map(EndpointEntity::getId).toList();
        if (!endpointIds.isEmpty()) {
            sceneRepository.deleteByEndpointIdIn(endpointIds);
        }
        endpointRepository.deleteByServerId(id);
        if (attachmentRepository != null) {
            attachmentRepository.deleteByServerId(id);
        }
        if (aiDataCleanupService != null) {
            aiDataCleanupService.deleteByServerId(id);
        }
        serverRepository.deleteById(id);
        afterCommit(() -> {
            if (wasRunning) {
                serverManager.stop(server);
            }
            serverManager.destroyCache(id);
        });
    }

    @Transactional(readOnly = true)
    public GetServerResponse get(Long id) {
        ServerEntity server = getOrThrow(id);
        return new GetServerResponse(server.getId(), server.getName(), server.getDescription(), server.getEnvironment(), server.getTags(), server.getProtocol(), server.getHost(), server.getPort(), Boolean.TRUE.equals(server.getTlsEnabled()), !StringUtils.isBlank(server.getCertPem()) && !StringUtils.isBlank(server.getKeyPem()), server.getStatus(), Boolean.TRUE.equals(server.getRestartRequired()), server.getUserId(), null, server.getCreatedAt());
    }

    @Transactional(readOnly = true)
    public GetServerConnectionResponse getConnectionInfo(Long id) {
        ServerEntity server = getOrThrow(id);
        String host = publicHost(server.getHost());
        ProtocolEnum protocol = server.getProtocol();
        boolean tls = Boolean.TRUE.equals(server.getTlsEnabled());
        String example = buildExample(protocol, host, server.getPort(), tls);
        return new GetServerConnectionResponse(server.getProtocol().name(), host, server.getPort(), tls, example);
    }

    @Transactional(readOnly = true)
    public GetServerHealthResponse getHealth(Long id) {
        ServerEntity server = getOrThrow(id);
        boolean runtimeRunning = serverManager.isRunning(id);
        RuntimeServerStatusEnum runtimeStatus = runtimeRunning ? RuntimeServerStatusEnum.RUNNING : RuntimeServerStatusEnum.STOPPED;
        long endpointCount = endpointRepository.countByServerId(id);
        long sceneCount = sceneRepository.countByServerId(id);
        List<ServerLimitationEnum> limitations = new ArrayList<>();
        List<ServerDiagnosticResponse> diagnostics = new ArrayList<>();
        if (server.getProtocol() == ProtocolEnum.COAP) {
            limitations.add(ServerLimitationEnum.COAP_ENDPOINT_CHANGES_REQUIRE_RESTART);
        }
        if (server.getStatus() == ServerStatusEnum.RUNNING && !runtimeRunning) {
            diagnostics.add(diagnostic(ServerDiagnosticCodeEnum.CONFIGURED_RUNNING_RUNTIME_STOPPED,
                    DiagnosticSeverityEnum.ERROR, DiagnosticActionEnum.START));
        } else if (server.getStatus() != ServerStatusEnum.RUNNING && runtimeRunning) {
            diagnostics.add(diagnostic(ServerDiagnosticCodeEnum.CONFIGURED_STOPPED_RUNTIME_RUNNING,
                    DiagnosticSeverityEnum.ERROR, DiagnosticActionEnum.STOP));
        }
        if (server.getStatus() == ServerStatusEnum.ERROR) {
            diagnostics.add(diagnostic(ServerDiagnosticCodeEnum.CONFIGURED_ERROR,
                    DiagnosticSeverityEnum.ERROR, DiagnosticActionEnum.REVIEW_CONFIGURATION));
        }
        if (endpointCount == 0) {
            diagnostics.add(diagnostic(ServerDiagnosticCodeEnum.NO_ENDPOINTS,
                    DiagnosticSeverityEnum.WARNING, DiagnosticActionEnum.ADD_ENDPOINT));
        } else if (sceneCount == 0) {
            diagnostics.add(diagnostic(ServerDiagnosticCodeEnum.NO_SCENES,
                    DiagnosticSeverityEnum.WARNING, DiagnosticActionEnum.ADD_SCENE));
        }
        boolean restartRequired = Boolean.TRUE.equals(server.getRestartRequired());
        if (restartRequired) {
            diagnostics.add(diagnostic(ServerDiagnosticCodeEnum.RESTART_REQUIRED,
                    DiagnosticSeverityEnum.WARNING, DiagnosticActionEnum.RESTART));
        }
        boolean consistent = (server.getStatus() == ServerStatusEnum.RUNNING) == runtimeRunning
                && server.getStatus() != ServerStatusEnum.STARTING;
        return new GetServerHealthResponse(server.getStatus(), runtimeStatus, consistent, endpointCount, sceneCount,
                restartRequired, limitations, diagnostics);
    }

    @Transactional(readOnly = true)
    public Page<ListServerResponseItem> page(ServerPageQuery query) {
        Long workspaceId = query.workspaceId();
        if (workspaceId != null) {
            workspaceService.requireRead(workspaceId);
        } else {
            Asserts.isTrue(SecurityUtils.isAdmin(), WorkspaceErrorCodeEnum.WORKSPACE_REQUIRED);
        }
        String sortColumn = SORTABLE_COLUMNS.contains(query.getSort()) ? query.getSort() : DEFAULT_SORT_COLUMN;
        Sort.Direction sortDirection = "asc".equalsIgnoreCase(query.direction()) ? Sort.Direction.ASC : Sort.Direction.DESC;
        Pageable pageable = PageUtils.of(query.getPage(), query.getSize(),
                JpaSort.unsafe(sortDirection, "s.\"" + sortColumn + "\"")
                        .and(JpaSort.unsafe(Sort.Direction.ASC, "s.\"id\"")));
        ServerStatusEnum serverStatus = query.status();
        ProtocolEnum serverProtocol = query.protocol();
        ServerEnvironmentEnum serverEnvironment = query.environment();
        var result = serverRepository.findPage(serverProtocol == null ? null : serverProtocol.name(),
                serverStatus == null ? null : serverStatus.name(),
                serverEnvironment == null ? null : serverEnvironment.name(),
                StringUtils.trimToNull(query.tag()), SecurityUtils.isAdmin() ? null : workspaceId,
                StringUtils.trimToNull(query.keyword()), pageable);
        Map<Long, String> userNames = resolveUserNames(result.getContent());
        List<ListServerResponseItem> views = result.getContent().stream()
                .map(s -> toResponse(s, userNames.get(s.getUserId())))
                .collect(Collectors.toList());
        return new Page<>(views, result.getTotalElements());
    }

    private Map<Long, String> resolveUserNames(List<ServerEntity> servers) {
        List<Long> userIds = servers.stream().map(ServerEntity::getUserId).distinct().collect(Collectors.toList());
        if (userIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return userRepository.findByIdIn(userIds).stream()
                .collect(Collectors.toMap(UserEntity::getId,
                        u -> u.getName() != null ? u.getName() : u.getUsername()));
    }

    private void ensureNameAvailable(long workspaceId, String name, Long excludeId) {
        Asserts.isTrue(serverRepository.countByUserIdAndName(workspaceId, name, excludeId) == 0,
                ServerErrorCodeEnum.SERVER_NAME_EXISTS);
    }

    private void ensurePortAvailable(Integer port, Long excludeId) {
        Asserts.isTrue(serverRepository.countByPort(port, excludeId) == 0,
                ServerErrorCodeEnum.PORT_IN_USE, String.valueOf(port));
    }

    private ProtocolEnum parseProtocol(String protocol) {
        if (StringUtils.isBlank(protocol)) {
            return null;
        }
        try {
            return ProtocolEnum.valueOf(protocol);
        } catch (IllegalArgumentException e) {
            throw new ServiceException(ServerErrorCodeEnum.PROTOCOL_NOT_SUPPORTED);
        }
    }

    private String buildExample(ProtocolEnum protocol, String host, int port, boolean tls) {
        switch (protocol) {
            case HTTP:
                return (tls ? "https" : "http") + "://" + host + ":" + port + "/";
            case SNMP:
                return "snmpget -v2c -c public " + host + ":" + port + " <oid>";
            case DIAMETER:
                return "diameter peer " + host + ":" + port;
            case COAP:
                return "coap://" + host + ":" + port + "/";
            case WEBSOCKET:
                return (tls ? "wss" : "ws") + "://" + host + ":" + port + "/";
            case SMPP:
                return (tls ? "smpps" : "smpp") + "://" + host + ":" + port;
            case LDAP:
                return (tls ? "ldaps" : "ldap") + "://" + host + ":" + port;
            case RADIUS:
                return "radius://" + host + ":" + port + " (shared-secret: testing123)";
            default:
                throw new IllegalArgumentException("Unsupported protocol: " + protocol);
        }
    }

    private String normalizeHost(String host) {
        if (StringUtils.isBlank(host)) {
            return "0.0.0.0";
        }
        return host.trim();
    }

    private String publicHost(String host) {
        if (StringUtils.isBlank(host) || "0.0.0.0".equals(host) || "::".equals(host)) {
            return "127.0.0.1";
        }
        return host;
    }

    private void afterCommit(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            action.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }

    public ListServerResponseItem toResponse(ServerEntity server) {
        return toResponse(server, null);
    }

    private ListServerResponseItem toResponse(ServerEntity server, String userName) {
        return new ListServerResponseItem(server.getId(), server.getName(), server.getDescription(), server.getEnvironment(),
                server.getTags(), server.getProtocol(), server.getHost(), server.getPort(),
                Boolean.TRUE.equals(server.getTlsEnabled()), !StringUtils.isBlank(server.getCertPem()) && !StringUtils.isBlank(server.getKeyPem()),
                server.getStatus(), Boolean.TRUE.equals(server.getRestartRequired()),
                server.getUserId(), userName, server.getCreatedAt());
    }

    @Transactional
    public CloneServerResponse clone(Long sourceId, String newName) {
        ServerEntity source = getOrThrow(sourceId);
        Long workspaceId = source.getWorkspaceId();
        if (workspaceId != null) {
            workspaceService.requireWrite(workspaceId);
        }
        String name = newName != null && !newName.trim().isEmpty() ? newName.trim() : source.getName() + " (copy)";
        ensureNameAvailable(workspaceId == null ? 0L : workspaceId, name, null);
        int freePort = findFreePort(source.getPort());
        ServerEntity clone = new ServerEntity();
        clone.setName(name);
        clone.setDescription(source.getDescription());
        clone.setEnvironment(source.getEnvironment());
        clone.setTags(normalizeTags(source.getTags()));
        clone.setProtocol(source.getProtocol());
        clone.setHost(source.getHost());
        clone.setPort(freePort);
        clone.setTlsEnabled(source.getTlsEnabled());
        clone.setCertPem(source.getCertPem());
        clone.setKeyPem(source.getKeyPem());
        clone.setStatus(ServerStatusEnum.STOPPED);
        clone.setUserId(SecurityUtils.currentUserId());
        clone.setWorkspaceId(workspaceId);
        clone.setPanelsJson(source.getPanelsJson());
        serverRepository.save(clone);
        audit(clone, AuditActionEnum.CREATE);
        cloneEndpoints(clone, endpointRepository.findByServerIdOrderByIdDesc(sourceId));
        return new CloneServerResponse(clone.getId(), clone.getName(), clone.getDescription(), clone.getEnvironment(), clone.getTags(), clone.getProtocol(), clone.getHost(), clone.getPort(), Boolean.TRUE.equals(clone.getTlsEnabled()), !StringUtils.isBlank(clone.getCertPem()) && !StringUtils.isBlank(clone.getKeyPem()), clone.getStatus(), Boolean.TRUE.equals(clone.getRestartRequired()), clone.getUserId(), null, clone.getCreatedAt());
    }

    private void cloneEndpoints(ServerEntity clone, List<EndpointEntity> sourceEndpoints) {
        if (sourceEndpoints.isEmpty()) {
            return;
        }
        List<Long> endpointIds = sourceEndpoints.stream().map(EndpointEntity::getId).collect(Collectors.toList());
        Map<Long, List<SceneEntity>> scenesByEndpoint = new HashMap<>();
        for (SceneEntity scene : sceneRepository.findByEndpointIdInOrderByIdAsc(endpointIds)) {
            scenesByEndpoint.computeIfAbsent(scene.getEndpointId(), key -> new ArrayList<>()).add(scene);
        }
        for (EndpointEntity endpoint : sourceEndpoints) {
            EndpointEntity epClone = cloneEndpoint(clone, endpoint);
            for (SceneEntity scene : scenesByEndpoint.getOrDefault(endpoint.getId(), Collections.emptyList())) {
                sceneRepository.save(cloneScene(epClone, scene));
            }
        }
    }

    private EndpointEntity cloneEndpoint(ServerEntity clone, EndpointEntity endpoint) {
        EndpointEntity epClone = new EndpointEntity();
        epClone.setServerId(clone.getId());
        epClone.setName(endpoint.getName());
        epClone.setRoute(endpoint.getRoute());
        epClone.setRequestSchema(endpoint.getRequestSchema());
        epClone.setResponseSchema(endpoint.getResponseSchema());
        epClone.setResponseMode(endpoint.getResponseMode());
        epClone.setScriptLanguage(endpoint.getScriptLanguage());
        epClone.setScriptContent(endpoint.getScriptContent());
        return endpointRepository.save(epClone);
    }

    private SceneEntity cloneScene(EndpointEntity endpoint, SceneEntity scene) {
        SceneEntity sceneClone = new SceneEntity();
        sceneClone.setEndpointId(endpoint.getId());
        sceneClone.setName(scene.getName());
        sceneClone.setPriority(scene.getPriority());
        sceneClone.setCondition(scene.getCondition());
        sceneClone.setResponsePayload(scene.getResponsePayload());
        return sceneRepository.save(sceneClone);
    }

    @Transactional(readOnly = true)
    public ExportServerResponse exportConfig(Long serverId) {
        ServerEntity server = getOrThrow(serverId);
        ExportedServerConfig serverConfig = new ExportedServerConfig(
                server.getName(), server.getDescription(), server.getEnvironment(), server.getTags(),
                server.getProtocol().name(), server.getHost(),
                server.getPort(), server.getTlsEnabled(), server.getPanelsJson());

        List<EndpointEntity> endpoints = endpointRepository.findByServerIdOrderByIdDesc(serverId);
        Map<Long, List<SceneEntity>> scenesByEndpoint = new HashMap<>();
        if (!endpoints.isEmpty()) {
            List<Long> endpointIds = endpoints.stream().map(EndpointEntity::getId).collect(Collectors.toList());
            for (SceneEntity scene : sceneRepository.findByEndpointIdInOrderByIdAsc(endpointIds)) {
                scenesByEndpoint.computeIfAbsent(scene.getEndpointId(), key -> new ArrayList<>()).add(scene);
            }
        }
        List<EndpointExportResponse> exported = new ArrayList<>();
        for (EndpointEntity ep : endpoints) {
            exported.add(exportEndpoint(ep, scenesByEndpoint.getOrDefault(ep.getId(), Collections.emptyList())));
        }
        return new ExportServerResponse(serverConfig, exported);
    }

    private EndpointExportResponse exportEndpoint(EndpointEntity ep, List<SceneEntity> scenes) {
        List<SceneExportResponse> exportedScenes = new ArrayList<>();
        for (SceneEntity sc : scenes) {
            exportedScenes.add(new SceneExportResponse(sc.getName(), sc.getPriority(),
                    sc.getCondition(), sc.getResponsePayload()));
        }
        return new EndpointExportResponse(
                ep.getName(), ep.getRoute(), ep.getRequestSchema(), ep.getResponseSchema(),
                ep.getResponseMode() != null ? ep.getResponseMode().name() : ResponseModeEnum.SCENE.name(),
                ep.getScriptLanguage(), ep.getScriptContent(), exportedScenes);
    }

    @Transactional
    public ImportServerResponse importConfig(Long workspaceId, ExportServerResponse config) {
        Asserts.isTrue(workspaceId != null, WorkspaceErrorCodeEnum.WORKSPACE_REQUIRED);
        workspaceService.requireWrite(workspaceId);
        ExportedServerConfig serverConfig = config.getServer();
        String name = serverConfig.getName();
        ensureNameAvailable(workspaceId, name, null);
        int port = findFreePort(serverConfig.getPort());

        ServerEntity server = new ServerEntity();
        server.setName(name);
        server.setDescription(StringUtils.trimToNull(serverConfig.getDescription()));
        server.setEnvironment(serverConfig.getEnvironment() == null ? ServerEnvironmentEnum.DEVELOPMENT : serverConfig.getEnvironment());
        server.setTags(normalizeTags(serverConfig.getTags()));
        server.setProtocol(parseProtocol(serverConfig.getProtocol()));
        server.setHost(normalizeHost(serverConfig.getHost()));
        server.setPort(port);
        server.setTlsEnabled(Boolean.TRUE.equals(serverConfig.getTlsEnabled()));
        server.setStatus(ServerStatusEnum.STOPPED);
        server.setUserId(SecurityUtils.currentUserId());
        server.setWorkspaceId(workspaceId);
        server.setPanelsJson(serverConfig.getPanelsJson());
        serverRepository.save(server);
        audit(server, AuditActionEnum.CREATE);

        importEndpoints(server, config.getEndpoints());
        return new ImportServerResponse(server.getId(), server.getName(), server.getDescription(), server.getEnvironment(), server.getTags(), server.getProtocol(), server.getHost(), server.getPort(), Boolean.TRUE.equals(server.getTlsEnabled()), !StringUtils.isBlank(server.getCertPem()) && !StringUtils.isBlank(server.getKeyPem()), server.getStatus(), Boolean.TRUE.equals(server.getRestartRequired()), server.getUserId(), null, server.getCreatedAt());
    }

    private void importEndpoints(ServerEntity server, List<EndpointExportResponse> endpoints) {
        if (endpoints == null) {
            return;
        }
        for (EndpointExportResponse epConfig : endpoints) {
            EndpointEntity ep = new EndpointEntity();
            ep.setServerId(server.getId());
            ep.setName(epConfig.getName());
            ep.setRoute(epConfig.getRoute());
            ep.setRequestSchema(epConfig.getRequestSchema());
            ep.setResponseSchema(epConfig.getResponseSchema());
            ep.setResponseMode(parseResponseMode(epConfig.getResponseMode()));
            ep.setScriptLanguage(epConfig.getScriptLanguage());
            ep.setScriptContent(epConfig.getScriptContent());
            endpointRepository.save(ep);
            importScenes(ep, epConfig.getScenes());
        }
    }

    private void importScenes(EndpointEntity endpoint, List<SceneExportResponse> scenes) {
        if (scenes == null) {
            return;
        }
        for (SceneExportResponse scConfig : scenes) {
            SceneEntity sc = new SceneEntity();
            sc.setEndpointId(endpoint.getId());
            sc.setName(scConfig.getName());
            sc.setPriority(scConfig.getPriority() != null ? scConfig.getPriority() : 0);
            sc.setCondition(scConfig.getCondition());
            sc.setResponsePayload(scConfig.getResponsePayload());
            sceneRepository.save(sc);
        }
    }

    private ResponseModeEnum parseResponseMode(String responseMode) {
        if (responseMode == null || responseMode.isBlank()) {
            return ResponseModeEnum.SCENE;
        }
        try {
            return ResponseModeEnum.valueOf(responseMode);
        } catch (IllegalArgumentException e) {
            throw new ServiceException(EndpointErrorCodeEnum.RESPONSE_MODE_INVALID);
        }
    }

    private int findFreePort(Integer preferred) {
        int start = preferred != null ? preferred : DEFAULT_PORT;
        java.util.Set<Integer> occupied = serverRepository.findOccupiedPortsInRange(start, start + PREFERRED_PORT_SCAN_RANGE);
        for (int p = start; p < start + PREFERRED_PORT_SCAN_RANGE; p++) {
            if (!occupied.contains(p)) {
                return p;
            }
        }
        occupied = serverRepository.findOccupiedPortsInRange(FALLBACK_PORT_SCAN_START, FALLBACK_PORT_SCAN_END);
        for (int p = FALLBACK_PORT_SCAN_START; p < FALLBACK_PORT_SCAN_END; p++) {
            if (!occupied.contains(p)) {
                return p;
            }
        }
        throw new ServiceException(ServerErrorCodeEnum.PORT_IN_USE);
    }

    public void markRestartRequired(ServerEntity server) {
        if (server.getProtocol() == ProtocolEnum.COAP && server.getStatus() == ServerStatusEnum.RUNNING) {
            server.setRestartRequired(true);
            serverRepository.updateRestartRequired(server.getId(), true);
        }
    }

    private List<String> normalizeTags(List<String> tags) {
        if (tags == null) {
            return new ArrayList<>();
        }
        LinkedHashSet<String> normalized = tags.stream()
                .map(StringUtils::trimToNull)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        return new ArrayList<>(normalized);
    }

    private ServerDiagnosticResponse diagnostic(ServerDiagnosticCodeEnum code, DiagnosticSeverityEnum severity,
                                                DiagnosticActionEnum action) {
        return new ServerDiagnosticResponse(code, severity, action);
    }

    private void audit(ServerEntity server, AuditActionEnum action) {
        auditLogService.record(server.getWorkspaceId(), action, AuditResourceTypeEnum.SERVER,
                server.getId(), server.getName());
    }
}
