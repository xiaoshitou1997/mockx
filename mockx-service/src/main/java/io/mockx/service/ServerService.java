package io.mockx.service;

import io.mockx.common.error.CommonErrorCodeEnum;

import io.mockx.enums.Protocol;
import io.mockx.util.PageUtils;
import io.mockx.enums.AuditAction;
import io.mockx.enums.AuditResourceType;
import io.mockx.enums.DiagnosticAction;
import io.mockx.enums.DiagnosticSeverity;
import io.mockx.enums.RuntimeServerStatus;
import io.mockx.enums.ServerDiagnosticCode;
import io.mockx.enums.ServerEnvironment;
import io.mockx.enums.ServerLimitation;
import io.mockx.enums.ServerStatus;
import io.mockx.common.error.ServiceException;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.dto.server.ServerExportView;
import io.mockx.dto.server.ServerConfig;
import io.mockx.dto.server.ServerDiagnosticView;
import io.mockx.dto.server.ServerHealthView;
import io.mockx.dto.server.EndpointExportView;
import io.mockx.dto.server.SceneExportView;
import io.mockx.common.web.Page;
import io.mockx.dto.server.ConnectionInfo;
import io.mockx.dto.server.CreateServerRequest;
import io.mockx.dto.server.ServerView;
import io.mockx.dto.server.UpdateServerRequest;
import io.mockx.entity.EndpointEntity;
import io.mockx.entity.SceneEntity;
import io.mockx.entity.ServerEntity;
import io.mockx.entity.UserEntity;
import io.mockx.enums.ResponseMode;
import io.mockx.repository.AttachmentRepository;
import io.mockx.repository.EndpointRepository;
import io.mockx.repository.SceneRepository;
import io.mockx.repository.ServerRepository;
import io.mockx.repository.UserRepository;
import io.mockx.security.SecurityUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.JpaSort;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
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
import java.util.stream.Collectors;

@Service
public class ServerService {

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
                         ServerManager serverManager) {
        this(serverRepository, endpointRepository, sceneRepository, userRepository, serverManager,
                null, null, null, null);
    }

    public ServerService(ServerRepository serverRepository,
                         EndpointRepository endpointRepository,
                         SceneRepository sceneRepository,
                         UserRepository userRepository,
                         ServerManager serverManager,
                         WorkspaceService workspaceService) {
        this(serverRepository, endpointRepository, sceneRepository, userRepository, serverManager,
                workspaceService, null, null, null);
    }

    @Autowired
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
        ServerEntity server = serverRepository.findById(id)
                .orElseThrow(() -> new ServiceException(MockxErrorCodeEnum.SERVER_NOT_FOUND));
        if (workspaceService != null && server.getWorkspaceId() != null) {
            workspaceService.requireRead(server.getWorkspaceId());
        } else if (!SecurityUtils.isAdmin() && !SecurityUtils.currentUserId().equals(server.getUserId())) {
            throw new ServiceException(MockxErrorCodeEnum.SERVER_FORBIDDEN);
        }
        return server;
    }

    public ServerEntity getWritableOrThrow(Long id) {
        ServerEntity server = getOrThrow(id);
        // 写授权由 requireWrite 决定（2026-09-20 裁决：admin 纯管理角色，requireWrite 一律拒绝 admin）
        if (workspaceService != null && server.getWorkspaceId() != null) {
            workspaceService.requireWrite(server.getWorkspaceId());
        }
        return server;
    }

    /** 批量取 Server 名称（id → name），供列表页一次性映射，避免逐行单查（规范条款 22）。 */
    @Transactional(readOnly = true)
    public Map<Long, String> namesByIds(Collection<Long> ids) {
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
    public ServerView create(Long workspaceId, CreateServerRequest request) {
        if (workspaceId == null) {
            throw new ServiceException(MockxErrorCodeEnum.WORKSPACE_REQUIRED);
        }
        workspaceService.requireWrite(workspaceId);
        long userId = SecurityUtils.currentUserId();
        ensureNameAvailable(workspaceId, request.getName(), null);
        ensurePortAvailable(request.getPort(), null);
        if (request.isTlsEnabled() && (StringUtils.isBlank(request.getCertPem()) || StringUtils.isBlank(request.getKeyPem()))) {
            throw new ServiceException(MockxErrorCodeEnum.TLS_REQUIRES_CERT);
        }
        ServerEntity server = new ServerEntity();
        server.setName(request.getName());
        server.setDescription(StringUtils.trimToNull(request.getDescription()));
        server.setEnvironment(request.getEnvironment() == null ? ServerEnvironment.DEVELOPMENT : request.getEnvironment());
        server.setTags(normalizeTags(request.getTags()));
        server.setProtocol(request.getProtocol());
        server.setHost(normalizeHost(request.getHost()));
        server.setPort(request.getPort());
        server.setTlsEnabled(request.isTlsEnabled());
        server.setCertPem(request.getCertPem());
        server.setKeyPem(request.getKeyPem());
        server.setStatus(ServerStatus.STOPPED);
        server.setUserId(userId);
        server.setWorkspaceId(workspaceId);
        serverRepository.save(server);
        audit(server, AuditAction.CREATE);
        return toView(server);
    }

    @Transactional
    public ServerView update(Long id, UpdateServerRequest request) {
        ServerEntity server = getWritableOrThrow(id);
        boolean running = server.getStatus() == ServerStatus.RUNNING;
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
        if (Boolean.TRUE.equals(server.getTlsEnabled()) && (StringUtils.isBlank(server.getCertPem()) || StringUtils.isBlank(server.getKeyPem()))) {
            throw new ServiceException(MockxErrorCodeEnum.TLS_REQUIRES_CERT);
        }
        serverRepository.save(server);
        audit(server, AuditAction.UPDATE);
        if (restartRequired) {
            afterCommit(() -> serverManager.restart(server));
        }
        return toView(server);
    }

    @Transactional
    public void start(Long id) {
        ServerEntity server = getWritableOrThrow(id);
        if (server.getStatus() == ServerStatus.RUNNING && serverManager.isRunning(id)) {
            return;
        }
        serverManager.start(server);
        serverRepository.updateRestartRequired(id, false);
        audit(server, AuditAction.START);
    }

    @Transactional
    public void stop(Long id) {
        ServerEntity server = getWritableOrThrow(id);
        serverManager.stop(server);
        serverRepository.updateRestartRequired(id, false);
        audit(server, AuditAction.STOP);
    }

    @Transactional
    public void restart(Long id) {
        ServerEntity server = getWritableOrThrow(id);
        serverManager.restart(server);
        serverRepository.updateRestartRequired(id, false);
        audit(server, AuditAction.RESTART);
    }

    @Transactional
    public void delete(Long id) {
        ServerEntity server = getWritableOrThrow(id);
        if (server.getStatus() == ServerStatus.RUNNING) {
            serverManager.stop(server);
        }
        audit(server, AuditAction.DELETE);
        List<EndpointEntity> endpoints = endpointRepository.findByServerIdOrderByIdDesc(id);
        for (EndpointEntity endpoint : endpoints) {
            sceneRepository.deleteByEndpointId(endpoint.getId());
        }
        endpointRepository.deleteByServerId(id);
        // 附件随 server 级联删除，避免孤儿附件使用户附件列表整体 404
        if (attachmentRepository != null) {
            attachmentRepository.deleteByServerId(id);
        }
        // AI 会话/消息/计划/执行记录随 server 级联删除，避免会话分页统计到无法渲染的孤儿
        if (aiDataCleanupService != null) {
            aiDataCleanupService.deleteByServerId(id);
        }
        serverRepository.deleteById(id);
        serverManager.destroyCache(id);
    }

    // readOnly 事务：纯读路径，声明只读语义（大文本列已走 LONGVARCHAR，无 oid 读取约束）
    @Transactional(readOnly = true)
    public ServerView get(Long id) {
        ServerEntity server = getOrThrow(id);
        return toView(server);
    }

    @Transactional(readOnly = true)
    public ConnectionInfo connectionInfo(Long id) {
        ServerEntity server = getOrThrow(id);
        String host = publicHost(server.getHost());
        Protocol protocol = server.getProtocol();
        boolean tls = Boolean.TRUE.equals(server.getTlsEnabled());
        String example = buildExample(protocol, host, server.getPort(), tls);
        return new ConnectionInfo(server.getProtocol().name(), host, server.getPort(), tls, example);
    }

    @Transactional(readOnly = true)
    public ServerHealthView health(Long id) {
        ServerEntity server = getOrThrow(id);
        boolean runtimeRunning = serverManager.isRunning(id);
        RuntimeServerStatus runtimeStatus = runtimeRunning ? RuntimeServerStatus.RUNNING : RuntimeServerStatus.STOPPED;
        long endpointCount = endpointRepository.countByServerId(id);
        long sceneCount = sceneRepository.countByServerId(id);
        List<ServerLimitation> limitations = new ArrayList<>();
        List<ServerDiagnosticView> diagnostics = new ArrayList<>();
        if (server.getProtocol() == Protocol.COAP) {
            limitations.add(ServerLimitation.COAP_ENDPOINT_CHANGES_REQUIRE_RESTART);
        }
        if (server.getStatus() == ServerStatus.RUNNING && !runtimeRunning) {
            diagnostics.add(diagnostic(ServerDiagnosticCode.CONFIGURED_RUNNING_RUNTIME_STOPPED,
                    DiagnosticSeverity.ERROR, DiagnosticAction.START));
        } else if (server.getStatus() != ServerStatus.RUNNING && runtimeRunning) {
            diagnostics.add(diagnostic(ServerDiagnosticCode.CONFIGURED_STOPPED_RUNTIME_RUNNING,
                    DiagnosticSeverity.ERROR, DiagnosticAction.STOP));
        }
        if (server.getStatus() == ServerStatus.ERROR) {
            diagnostics.add(diagnostic(ServerDiagnosticCode.CONFIGURED_ERROR,
                    DiagnosticSeverity.ERROR, DiagnosticAction.REVIEW_CONFIGURATION));
        }
        if (endpointCount == 0) {
            diagnostics.add(diagnostic(ServerDiagnosticCode.NO_ENDPOINTS,
                    DiagnosticSeverity.WARNING, DiagnosticAction.ADD_ENDPOINT));
        } else if (sceneCount == 0) {
            diagnostics.add(diagnostic(ServerDiagnosticCode.NO_SCENES,
                    DiagnosticSeverity.WARNING, DiagnosticAction.ADD_SCENE));
        }
        boolean restartRequired = Boolean.TRUE.equals(server.getRestartRequired());
        if (restartRequired) {
            diagnostics.add(diagnostic(ServerDiagnosticCode.RESTART_REQUIRED,
                    DiagnosticSeverity.WARNING, DiagnosticAction.RESTART));
        }
        boolean consistent = (server.getStatus() == ServerStatus.RUNNING) == runtimeRunning
                && server.getStatus() != ServerStatus.STARTING;
        return new ServerHealthView(server.getStatus(), runtimeStatus, consistent, endpointCount, sceneCount,
                restartRequired, limitations, diagnostics);
    }

    @Transactional(readOnly = true)
    public Page<ServerView> page(Long workspaceId, long page, long size, String protocol, String status,
                                       String environment, String tag, String keyword, String sort, String direction) {
        if (workspaceId != null) {
            workspaceService.requireRead(workspaceId);
        } else if (!SecurityUtils.isAdmin()) {
            throw new ServiceException(MockxErrorCodeEnum.WORKSPACE_REQUIRED);
        }
        // native 查询排序经 JpaSort.unsafe 原样注入（带引号小写列名 + s. 别名）：
        // 普通 Sort 属性会被 QueryUtils 拒绝引号片段，H2/PG 双方言下须精确列名匹配（见 ServerRepository.findPage）
        String sortColumn = "name".equals(sort) || "protocol".equals(sort) || "status".equals(sort)
                ? sort : "created_at";
        Sort.Direction sortDirection = "asc".equalsIgnoreCase(direction) ? Sort.Direction.ASC : Sort.Direction.DESC;
        Pageable pageable = PageUtils.of(page, size,
                JpaSort.unsafe(sortDirection, "s.\"" + sortColumn + "\"")
                        .and(JpaSort.unsafe(Sort.Direction.ASC, "s.\"id\"")));
        ServerStatus serverStatus = StringUtils.isBlank(status) ? null : ServerStatus.valueOf(status);
        Protocol serverProtocol = parseProtocol(protocol);
        ServerEnvironment serverEnvironment = StringUtils.isBlank(environment) ? null : ServerEnvironment.valueOf(environment);
        // native 查询枚举参数按 ordinal 绑定（native 不看 @Enumerated）：以 name() 字符串进 SQL
        var result = serverRepository.findPage(serverProtocol == null ? null : serverProtocol.name(),
                serverStatus == null ? null : serverStatus.name(),
                serverEnvironment == null ? null : serverEnvironment.name(),
                StringUtils.trimToNull(tag), SecurityUtils.isAdmin() ? null : workspaceId,
                StringUtils.trimToNull(keyword), pageable);
        Map<Long, String> userNames = resolveUserNames(result.getContent());
        List<ServerView> views = result.getContent().stream()
                .map(s -> toView(s, userNames.get(s.getUserId())))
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
        if (serverRepository.countByUserIdAndName(workspaceId, name, excludeId) > 0) {
            throw new ServiceException(MockxErrorCodeEnum.SERVER_NAME_EXISTS);
        }
    }

    private void ensurePortAvailable(Integer port, Long excludeId) {
        if (serverRepository.countByPort(port, excludeId) > 0) {
            throw new ServiceException(MockxErrorCodeEnum.PORT_IN_USE, String.valueOf(port));
        }
    }

    private Protocol parseProtocol(String protocol) {
        if (StringUtils.isBlank(protocol)) {
            return null;
        }
        try {
            return Protocol.valueOf(protocol);
        } catch (IllegalArgumentException e) {
            throw new ServiceException(MockxErrorCodeEnum.PROTOCOL_NOT_SUPPORTED);
        }
    }

    private String buildExample(Protocol protocol, String host, int port, boolean tls) {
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

    public ServerView toView(ServerEntity server) {
        return toView(server, null);
    }

    private ServerView toView(ServerEntity server, String userName) {
        return new ServerView(server.getId(), server.getName(), server.getDescription(), server.getEnvironment(),
                server.getTags(), server.getProtocol(), server.getHost(), server.getPort(),
                Boolean.TRUE.equals(server.getTlsEnabled()), !StringUtils.isBlank(server.getCertPem()) && !StringUtils.isBlank(server.getKeyPem()),
                server.getStatus(), Boolean.TRUE.equals(server.getRestartRequired()),
                server.getUserId(), userName, server.getCreatedAt());
    }

    @Transactional
    public ServerView clone(Long sourceId, String newName) {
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
        clone.setStatus(ServerStatus.STOPPED);
        clone.setUserId(SecurityUtils.currentUserId());
        clone.setWorkspaceId(workspaceId);
        clone.setPanelsJson(source.getPanelsJson());
        serverRepository.save(clone);
        audit(clone, AuditAction.CREATE);

        for (EndpointEntity endpoint : endpointRepository.findByServerIdOrderByIdDesc(sourceId)) {
            EndpointEntity epClone = new EndpointEntity();
            epClone.setServerId(clone.getId());
            epClone.setName(endpoint.getName());
            epClone.setRoute(endpoint.getRoute());
            epClone.setRequestSchema(endpoint.getRequestSchema());
            epClone.setResponseSchema(endpoint.getResponseSchema());
            epClone.setResponseMode(endpoint.getResponseMode());
            epClone.setScriptLanguage(endpoint.getScriptLanguage());
            epClone.setScriptContent(endpoint.getScriptContent());
            endpointRepository.save(epClone);
            for (SceneEntity scene : sceneRepository.findByEndpointIdOrderByIdAsc(endpoint.getId())) {
                SceneEntity sceneClone = new SceneEntity();
                sceneClone.setEndpointId(epClone.getId());
                sceneClone.setName(scene.getName());
                sceneClone.setPriority(scene.getPriority());
                sceneClone.setCondition(scene.getCondition());
                sceneClone.setResponsePayload(scene.getResponsePayload());
                sceneRepository.save(sceneClone);
            }
        }
        return toView(clone);
    }

    @Transactional(readOnly = true)
    public ServerExportView exportConfig(Long serverId) {
        ServerEntity server = getOrThrow(serverId);
        ServerConfig serverConfig = new ServerConfig(
                server.getName(), server.getDescription(), server.getEnvironment(), server.getTags(),
                server.getProtocol().name(), server.getHost(),
                server.getPort(), server.getTlsEnabled(), server.getPanelsJson());

        List<EndpointExportView> endpoints = new ArrayList<>();
        for (EndpointEntity ep : endpointRepository.findByServerIdOrderByIdDesc(serverId)) {
            List<SceneExportView> scenes = new ArrayList<>();
            for (SceneEntity sc : sceneRepository.findByEndpointIdOrderByIdAsc(ep.getId())) {
                scenes.add(new SceneExportView(sc.getName(), sc.getPriority(),
                        sc.getCondition(), sc.getResponsePayload()));
            }
            endpoints.add(new EndpointExportView(
                    ep.getName(), ep.getRoute(), ep.getRequestSchema(), ep.getResponseSchema(),
                    ep.getResponseMode() != null ? ep.getResponseMode().name() : ResponseMode.SCENE.name(),
                    ep.getScriptLanguage(), ep.getScriptContent(), scenes));
        }
        return new ServerExportView(serverConfig, endpoints);
    }

    @Transactional
    public ServerView importConfig(Long workspaceId, ServerExportView config) {
        if (workspaceId == null) {
            throw new ServiceException(MockxErrorCodeEnum.WORKSPACE_REQUIRED);
        }
        workspaceService.requireWrite(workspaceId);
        // 前置校验：畸形导入（缺 server 段/名称/协议）返回 400 而非 500
        if (config == null || config.getServer() == null
                || StringUtils.isBlank(config.getServer().getName())
                || config.getServer().getProtocol() == null) {
            throw new ServiceException(CommonErrorCodeEnum.COMMON_PARAM_INVALID);
        }
        ServerConfig serverConfig = config.getServer();
        String name = serverConfig.getName();
        ensureNameAvailable(workspaceId, name, null);
        int port = findFreePort(serverConfig.getPort());

        ServerEntity server = new ServerEntity();
        server.setName(name);
        server.setDescription(StringUtils.trimToNull(serverConfig.getDescription()));
        server.setEnvironment(serverConfig.getEnvironment() == null ? ServerEnvironment.DEVELOPMENT : serverConfig.getEnvironment());
        server.setTags(normalizeTags(serverConfig.getTags()));
        Protocol protocol;
        try {
            protocol = Protocol.valueOf(serverConfig.getProtocol());
        } catch (IllegalArgumentException e) {
            // 协议白名单外（含已移除的 MQTT）显式 400，不落 BAD_REQUEST 笼统错误
            throw new ServiceException(MockxErrorCodeEnum.PROTOCOL_NOT_SUPPORTED);
        }
        server.setProtocol(protocol);
        server.setHost(normalizeHost(serverConfig.getHost()));
        server.setPort(port);
        server.setTlsEnabled(Boolean.TRUE.equals(serverConfig.getTlsEnabled()));
        server.setStatus(ServerStatus.STOPPED);
        server.setUserId(SecurityUtils.currentUserId());
        server.setWorkspaceId(workspaceId);
        server.setPanelsJson(serverConfig.getPanelsJson());
        serverRepository.save(server);
        audit(server, AuditAction.CREATE);

        List<EndpointExportView> endpoints = config.getEndpoints();
        if (endpoints != null) {
            for (EndpointExportView epConfig : endpoints) {
                EndpointEntity ep = new EndpointEntity();
                ep.setServerId(server.getId());
                ep.setName(epConfig.getName());
                ep.setRoute(epConfig.getRoute());
                ep.setRequestSchema(epConfig.getRequestSchema());
                ep.setResponseSchema(epConfig.getResponseSchema());
                ep.setResponseMode(epConfig.getResponseMode() != null ?
                        ResponseMode.valueOf(epConfig.getResponseMode()) : ResponseMode.SCENE);
                ep.setScriptLanguage(epConfig.getScriptLanguage());
                ep.setScriptContent(epConfig.getScriptContent());
                endpointRepository.save(ep);
                List<SceneExportView> scenes = epConfig.getScenes();
                if (scenes != null) {
                    for (SceneExportView scConfig : scenes) {
                        SceneEntity sc = new SceneEntity();
                        sc.setEndpointId(ep.getId());
                        sc.setName(scConfig.getName());
                        sc.setPriority(scConfig.getPriority() != null ? scConfig.getPriority() : 0);
                        sc.setCondition(scConfig.getCondition());
                        sc.setResponsePayload(scConfig.getResponsePayload());
                        sceneRepository.save(sc);
                    }
                }
            }
        }
        return toView(server);
    }

    private int findFreePort(Integer preferred) {
        int start = preferred != null ? preferred : 8080;
        for (int p = start; p < start + 100; p++) {
            if (serverRepository.countByPort(p, null) == 0) return p;
        }
        for (int p = 9000; p < 10000; p++) {
            if (serverRepository.countByPort(p, null) == 0) return p;
        }
        throw new ServiceException(MockxErrorCodeEnum.PORT_IN_USE);
    }

    public void markRestartRequired(ServerEntity server) {
        if (server.getProtocol() == Protocol.COAP && server.getStatus() == ServerStatus.RUNNING) {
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

    private ServerDiagnosticView diagnostic(ServerDiagnosticCode code, DiagnosticSeverity severity,
                                                DiagnosticAction action) {
        return new ServerDiagnosticView(code, severity, action);
    }

    private void audit(ServerEntity server, AuditAction action) {
        if (auditLogService != null) {
            auditLogService.record(server.getWorkspaceId(), action, AuditResourceType.SERVER,
                    server.getId(), server.getName());
        }
    }
}
