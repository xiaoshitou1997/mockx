package io.mockx.service;

import io.mockx.enums.Protocol;
import io.mockx.util.PageUtils;
import io.mockx.enums.AuditAction;
import io.mockx.enums.AuditResourceType;
import io.mockx.enums.ResponseMode;
import io.mockx.dto.PageResult;
import io.mockx.exception.BizException;
import io.mockx.exception.ErrorCode;
import io.mockx.dto.endpoint.CreateEndpointRequest;
import io.mockx.dto.endpoint.EndpointView;
import io.mockx.dto.endpoint.UpdateEndpointRequest;
import io.mockx.entity.EndpointEntity;
import io.mockx.entity.ServerEntity;
import io.mockx.repository.EndpointRepository;
import io.mockx.repository.SceneRepository;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class EndpointService {

    private final EndpointRepository endpointRepository;
    private final SceneRepository sceneRepository;
    private final ServerService serverService;
    private final ServerManager serverManager;
    private final ScriptEngineService scriptEngineService;
    private final AuditLogService auditLogService;

    public EndpointService(EndpointRepository endpointRepository,
                           SceneRepository sceneRepository,
                           ServerService serverService,
                           ServerManager serverManager,
                           ScriptEngineService scriptEngineService) {
        this(endpointRepository, sceneRepository, serverService, serverManager, scriptEngineService, null);
    }

    @Autowired
    public EndpointService(EndpointRepository endpointRepository,
                           SceneRepository sceneRepository,
                           ServerService serverService,
                           ServerManager serverManager,
                           ScriptEngineService scriptEngineService,
                           AuditLogService auditLogService) {
        this.endpointRepository = endpointRepository;
        this.sceneRepository = sceneRepository;
        this.serverService = serverService;
        this.serverManager = serverManager;
        this.scriptEngineService = scriptEngineService;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public EndpointEntity getOrThrow(Long id) {
        EndpointEntity endpoint = endpointRepository.findById(id)
                .orElseThrow(() -> BizException.of(ErrorCode.ENDPOINT_NOT_FOUND));
        serverService.getOrThrow(endpoint.getServerId());
        return endpoint;
    }

    public EndpointEntity getWritableOrThrow(Long id) {
        EndpointEntity endpoint = endpointRepository.findById(id)
                .orElseThrow(() -> BizException.of(ErrorCode.ENDPOINT_NOT_FOUND));
        serverService.getWritableOrThrow(endpoint.getServerId());
        return endpoint;
    }

    @Transactional
    public EndpointView create(Long serverId, CreateEndpointRequest request) {
        ServerEntity server = serverService.getWritableOrThrow(serverId);
        ensureRouteAvailable(serverId, server.getProtocol(), request.getRoute(), null);
        ResponseMode responseMode = request.getResponseMode() == null ? ResponseMode.SCENE : request.getResponseMode();
        validateResponseMode(responseMode, request.getScriptLanguage(), request.getScriptContent());

        EndpointEntity endpoint = new EndpointEntity();
        endpoint.setServerId(serverId);
        endpoint.setName(request.getName());
        endpoint.setRoute(request.getRoute());
        endpoint.setRequestSchema(request.getRequestSchema());
        endpoint.setResponseSchema(request.getResponseSchema());
        endpoint.setResponseMode(responseMode);
        endpoint.setScriptLanguage(responseMode == ResponseMode.SCRIPT ? request.getScriptLanguage() : null);
        endpoint.setScriptContent(responseMode == ResponseMode.SCRIPT ? request.getScriptContent() : null);
        endpointRepository.save(endpoint);
        audit(server, endpoint, AuditAction.CREATE);
        serverService.markRestartRequired(server);
        afterCommit(() -> serverManager.apply(server));
        return toView(endpoint);
    }

    @Transactional
    public EndpointView update(Long id, UpdateEndpointRequest request) {
        EndpointEntity endpoint = getWritableOrThrow(id);
        ServerEntity server = serverService.getWritableOrThrow(endpoint.getServerId());
        ensureRouteAvailable(endpoint.getServerId(), server.getProtocol(), request.getRoute(), id);
        ResponseMode responseMode = request.getResponseMode() == null ? ResponseMode.SCENE : request.getResponseMode();
        validateResponseMode(responseMode, request.getScriptLanguage(), request.getScriptContent());

        endpoint.setName(request.getName());
        endpoint.setRoute(request.getRoute());
        endpoint.setRequestSchema(request.getRequestSchema());
        endpoint.setResponseSchema(request.getResponseSchema());
        endpoint.setResponseMode(responseMode);
        endpoint.setScriptLanguage(responseMode == ResponseMode.SCRIPT ? request.getScriptLanguage() : null);
        endpoint.setScriptContent(responseMode == ResponseMode.SCRIPT ? request.getScriptContent() : null);
        endpointRepository.save(endpoint);
        audit(server, endpoint, AuditAction.UPDATE);
        serverService.markRestartRequired(server);
        afterCommit(() -> serverManager.apply(server));
        return toView(endpoint);
    }

    @Transactional
    public void delete(Long id) {
        EndpointEntity endpoint = getWritableOrThrow(id);
        ServerEntity server = serverService.getWritableOrThrow(endpoint.getServerId());
        audit(server, endpoint, AuditAction.DELETE);
        sceneRepository.deleteByEndpointId(id);
        endpointRepository.deleteById(id);
        serverService.markRestartRequired(server);
        afterCommit(() -> serverManager.apply(server));
    }

    // readOnly 事务：PostgreSQL 下 @Lob 列（oid）的读取要求非 auto-commit 连接
    @Transactional(readOnly = true)
    public List<EndpointView> listByServer(Long serverId) {
        serverService.getOrThrow(serverId);
        return endpointRepository.findByServerIdOrderByIdDesc(serverId)
                .stream().map(this::toView).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public PageResult<EndpointView> pageByServer(Long serverId, long page, long size) {
        serverService.getOrThrow(serverId);
        Pageable pageable = PageUtils.of(page, size, Sort.by(Sort.Direction.DESC, "id"));
        Page<EndpointEntity> result = endpointRepository.findByServerId(serverId, pageable);
        return new PageResult<>(result.getTotalElements(), page, size,
                result.getContent().stream().map(this::toView).collect(Collectors.toList()));
    }

    @Transactional(readOnly = true)
    public EndpointView get(Long id) {
        EndpointEntity endpoint = getOrThrow(id);
        return toView(endpoint);
    }

    /**
     * 协议原生冲突检测：遍历同 Server 下已有 Endpoint，比较 route 是否冲突。
     */
    private void ensureRouteAvailable(Long serverId, Protocol protocol, Map<String, Object> route, Long excludeId) {
        for (EndpointEntity other : endpointRepository.findByServerIdOrderByIdDesc(serverId)) {
            if (excludeId != null && excludeId.equals(other.getId())) {
                continue;
            }
            if (protocol.routesOverlap(route, other.getRoute())) {
                throw BizException.of(ErrorCode.ROUTE_CONFLICT);
            }
        }
    }

    public EndpointView toView(EndpointEntity endpoint) {
        return new EndpointView(endpoint.getId(), endpoint.getServerId(), endpoint.getName(),
                endpoint.getRoute(), endpoint.getRequestSchema(), endpoint.getResponseSchema(),
                endpoint.getResponseMode(), endpoint.getScriptLanguage(), endpoint.getScriptContent(),
                endpoint.getCreatedAt());
    }

    private void validateResponseMode(ResponseMode responseMode, String scriptLanguage, String scriptContent) {
        if (responseMode != ResponseMode.SCRIPT) {
            return;
        }
        if (StringUtils.isBlank(scriptLanguage)
                || StringUtils.isBlank(scriptContent)) {
            throw BizException.of(ErrorCode.SCRIPT_REQUIRES_LANG_CONTENT);
        }
        if (!scriptEngineService.supportedLanguages().contains(scriptLanguage)) {
            throw BizException.ofArgs(ErrorCode.SCRIPT_LANGUAGE_UNAVAILABLE, scriptLanguage);
        }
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

    private void audit(ServerEntity server, EndpointEntity endpoint, AuditAction action) {
        if (auditLogService != null) {
            auditLogService.record(server.getWorkspaceId(), action, AuditResourceType.ENDPOINT,
                    endpoint.getId(), endpoint.getName());
        }
    }
}
