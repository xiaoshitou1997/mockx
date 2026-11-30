package io.mockx.service;

import io.mockx.enums.Protocol;
import io.mockx.util.PageUtils;
import io.mockx.enums.AuditAction;
import io.mockx.enums.AuditResourceType;
import io.mockx.enums.ResponseMode;
import io.mockx.common.web.Page;
import io.mockx.common.error.Asserts;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.dto.endpoint.CreateEndpointRequest;
import io.mockx.dto.endpoint.ListEndpointRow;
import io.mockx.dto.endpoint.UpdateEndpointRequest;
import io.mockx.entity.EndpointEntity;
import io.mockx.entity.ServerEntity;
import io.mockx.repository.EndpointRepository;
import io.mockx.repository.SceneRepository;
import org.apache.commons.lang3.StringUtils;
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
        EndpointEntity endpoint = Asserts.notNull(endpointRepository.findById(id).orElse(null),
                MockxErrorCodeEnum.ENDPOINT_NOT_FOUND);
        serverService.getOrThrow(endpoint.getServerId());
        return endpoint;
    }

    @Transactional(readOnly = true)
    public EndpointEntity getWritableOrThrow(Long id) {
        EndpointEntity endpoint = Asserts.notNull(endpointRepository.findById(id).orElse(null),
                MockxErrorCodeEnum.ENDPOINT_NOT_FOUND);
        serverService.getWritableOrThrow(endpoint.getServerId());
        return endpoint;
    }

    @Transactional
    public ListEndpointRow create(Long serverId, CreateEndpointRequest request) {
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
        return toResponse(endpoint);
    }

    @Transactional
    public ListEndpointRow update(Long id, UpdateEndpointRequest request) {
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
        return toResponse(endpoint);
    }

    @Transactional
    public void delete(Long id) {
        EndpointEntity endpoint = getWritableOrThrow(id);
        ServerEntity server = serverService.getWritableOrThrow(endpoint.getServerId());
        audit(server, endpoint, AuditAction.DELETE);
        sceneRepository.deleteByEndpointIdIn(List.of(id));
        endpointRepository.deleteById(id);
        serverService.markRestartRequired(server);
        afterCommit(() -> serverManager.apply(server));
    }

    @Transactional(readOnly = true)
    public List<ListEndpointRow> listByServer(Long serverId) {
        serverService.getOrThrow(serverId);
        return endpointRepository.findTop200ByServerIdOrderByIdDesc(serverId)
                .stream().map(this::toResponse).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public Page<ListEndpointRow> pageByServer(Long serverId, long page, long size) {
        serverService.getOrThrow(serverId);
        Pageable pageable = PageUtils.of(page, size, Sort.by(Sort.Direction.DESC, "id"));
        var result = endpointRepository.findByServerId(serverId, pageable);
        return new Page<>(result.getContent().stream().map(this::toResponse).collect(Collectors.toList()), result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public ListEndpointRow get(Long id) {
        EndpointEntity endpoint = getOrThrow(id);
        return toResponse(endpoint);
    }

    private void ensureRouteAvailable(Long serverId, Protocol protocol, Map<String, Object> route, Long excludeId) {
        for (EndpointEntity other : endpointRepository.findByServerIdOrderByIdDesc(serverId)) {
            if (excludeId != null && excludeId.equals(other.getId())) {
                continue;
            }
            Asserts.isTrue(!protocol.routesOverlap(route, other.getRoute()), MockxErrorCodeEnum.ROUTE_CONFLICT);
        }
    }

    public ListEndpointRow toResponse(EndpointEntity endpoint) {
        return new ListEndpointRow(endpoint.getId(), endpoint.getServerId(), endpoint.getName(),
                endpoint.getRoute(), endpoint.getRequestSchema(), endpoint.getResponseSchema(),
                endpoint.getResponseMode(), endpoint.getScriptLanguage(), endpoint.getScriptContent(),
                endpoint.getCreatedAt());
    }

    private void validateResponseMode(ResponseMode responseMode, String scriptLanguage, String scriptContent) {
        if (responseMode != ResponseMode.SCRIPT) {
            return;
        }
        Asserts.isTrue(StringUtils.isNotBlank(scriptLanguage) && StringUtils.isNotBlank(scriptContent),
                MockxErrorCodeEnum.SCRIPT_REQUIRES_LANG_CONTENT);
        Asserts.isTrue(scriptEngineService.supportedLanguages().contains(scriptLanguage),
                MockxErrorCodeEnum.SCRIPT_LANGUAGE_UNAVAILABLE, scriptLanguage);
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
