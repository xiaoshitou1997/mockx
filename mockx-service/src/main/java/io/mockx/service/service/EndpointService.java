package io.mockx.service.service;

import io.mockx.service.response.endpoint.UpdateEndpointResponse;
import io.mockx.service.response.endpoint.ListEndpointResponse;
import io.mockx.service.response.endpoint.GetEndpointResponse;
import io.mockx.service.response.endpoint.CreateEndpointResponse;
import io.mockx.service.enums.ProtocolEnum;
import io.mockx.common.util.PageUtils;
import io.mockx.service.enums.AuditActionEnum;
import io.mockx.service.enums.AuditResourceTypeEnum;
import io.mockx.service.enums.ResponseModeEnum;
import io.mockx.common.web.Page;
import io.mockx.common.error.Asserts;
import io.mockx.service.request.endpoint.CreateEndpointRequest;
import io.mockx.service.response.endpoint.ListEndpointResponseItem;
import io.mockx.service.request.endpoint.UpdateEndpointRequest;
import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.entity.ServerEntity;
import io.mockx.service.repository.EndpointRepository;
import io.mockx.service.repository.SceneRepository;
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
import io.mockx.service.exception.EndpointErrorCodeEnum;
import io.mockx.service.exception.ScriptErrorCodeEnum;
import io.mockx.service.service.AuditLogService;

import io.mockx.service.service.ScriptEngineService;
import io.mockx.service.service.ServerManager;
import io.mockx.service.service.ServerService;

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
                EndpointErrorCodeEnum.ENDPOINT_NOT_FOUND);
        serverService.getOrThrow(endpoint.getServerId());
        return endpoint;
    }

    @Transactional(readOnly = true)
    public EndpointEntity getWritableOrThrow(Long id) {
        EndpointEntity endpoint = Asserts.notNull(endpointRepository.findById(id).orElse(null),
                EndpointErrorCodeEnum.ENDPOINT_NOT_FOUND);
        serverService.getWritableOrThrow(endpoint.getServerId());
        return endpoint;
    }

    @Transactional
    public CreateEndpointResponse create(Long serverId, CreateEndpointRequest request) {
        ServerEntity server = serverService.getWritableOrThrow(serverId);
        ensureRouteAvailable(serverId, server.getProtocol(), request.getRoute(), null);
        ResponseModeEnum responseMode = request.getResponseMode() == null ? ResponseModeEnum.SCENE : request.getResponseMode();
        validateResponseMode(responseMode, request.getScriptLanguage(), request.getScriptContent());

        EndpointEntity endpoint = new EndpointEntity();
        endpoint.setServerId(serverId);
        endpoint.setName(request.getName());
        endpoint.setRoute(request.getRoute());
        endpoint.setRequestSchema(request.getRequestSchema());
        endpoint.setResponseSchema(request.getResponseSchema());
        endpoint.setResponseMode(responseMode);
        endpoint.setScriptLanguage(responseMode == ResponseModeEnum.SCRIPT ? request.getScriptLanguage() : null);
        endpoint.setScriptContent(responseMode == ResponseModeEnum.SCRIPT ? request.getScriptContent() : null);
        endpointRepository.save(endpoint);
        audit(server, endpoint, AuditActionEnum.CREATE);
        serverService.markRestartRequired(server);
        afterCommit(() -> serverManager.apply(server));
        return new CreateEndpointResponse(endpoint.getId(), endpoint.getServerId(), endpoint.getName(), endpoint.getRoute(), endpoint.getRequestSchema(), endpoint.getResponseSchema(), endpoint.getResponseMode(), endpoint.getScriptLanguage(), endpoint.getScriptContent(), endpoint.getCreatedAt());
    }

    @Transactional
    public UpdateEndpointResponse update(Long id, UpdateEndpointRequest request) {
        EndpointEntity endpoint = getWritableOrThrow(id);
        ServerEntity server = serverService.getWritableOrThrow(endpoint.getServerId());
        ensureRouteAvailable(endpoint.getServerId(), server.getProtocol(), request.getRoute(), id);
        ResponseModeEnum responseMode = request.getResponseMode() == null ? ResponseModeEnum.SCENE : request.getResponseMode();
        validateResponseMode(responseMode, request.getScriptLanguage(), request.getScriptContent());

        endpoint.setName(request.getName());
        endpoint.setRoute(request.getRoute());
        endpoint.setRequestSchema(request.getRequestSchema());
        endpoint.setResponseSchema(request.getResponseSchema());
        endpoint.setResponseMode(responseMode);
        endpoint.setScriptLanguage(responseMode == ResponseModeEnum.SCRIPT ? request.getScriptLanguage() : null);
        endpoint.setScriptContent(responseMode == ResponseModeEnum.SCRIPT ? request.getScriptContent() : null);
        endpointRepository.save(endpoint);
        audit(server, endpoint, AuditActionEnum.UPDATE);
        serverService.markRestartRequired(server);
        afterCommit(() -> serverManager.apply(server));
        return new UpdateEndpointResponse(endpoint.getId(), endpoint.getServerId(), endpoint.getName(), endpoint.getRoute(), endpoint.getRequestSchema(), endpoint.getResponseSchema(), endpoint.getResponseMode(), endpoint.getScriptLanguage(), endpoint.getScriptContent(), endpoint.getCreatedAt());
    }

    @Transactional
    public void delete(Long id) {
        EndpointEntity endpoint = getWritableOrThrow(id);
        ServerEntity server = serverService.getWritableOrThrow(endpoint.getServerId());
        audit(server, endpoint, AuditActionEnum.DELETE);
        sceneRepository.deleteByEndpointIdIn(List.of(id));
        endpointRepository.deleteById(id);
        serverService.markRestartRequired(server);
        afterCommit(() -> serverManager.apply(server));
    }

    @Transactional(readOnly = true)
    public ListEndpointResponse listByServer(Long serverId) {
        serverService.getOrThrow(serverId);
        return new ListEndpointResponse(endpointRepository.findTop200ByServerIdOrderByIdDesc(serverId)
                .stream().map(this::toResponse).collect(Collectors.toList()));
    }

    @Transactional(readOnly = true)
    public Page<ListEndpointResponseItem> pageByServer(Long serverId, long page, long size) {
        serverService.getOrThrow(serverId);
        Pageable pageable = PageUtils.of(page, size, Sort.by(Sort.Direction.DESC, "id"));
        var result = endpointRepository.findByServerId(serverId, pageable);
        return new Page<>(result.getContent().stream().map(this::toResponse).collect(Collectors.toList()), result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public GetEndpointResponse get(Long id) {
        EndpointEntity endpoint = getOrThrow(id);
        return new GetEndpointResponse(endpoint.getId(), endpoint.getServerId(), endpoint.getName(), endpoint.getRoute(), endpoint.getRequestSchema(), endpoint.getResponseSchema(), endpoint.getResponseMode(), endpoint.getScriptLanguage(), endpoint.getScriptContent(), endpoint.getCreatedAt());
    }

    private void ensureRouteAvailable(Long serverId, ProtocolEnum protocol, Map<String, Object> route, Long excludeId) {
        for (EndpointEntity other : endpointRepository.findByServerIdOrderByIdDesc(serverId)) {
            if (excludeId != null && excludeId.equals(other.getId())) {
                continue;
            }
            Asserts.isTrue(!protocol.routesOverlap(route, other.getRoute()), EndpointErrorCodeEnum.ROUTE_CONFLICT);
        }
    }

    public ListEndpointResponseItem toResponse(EndpointEntity endpoint) {
        return new ListEndpointResponseItem(endpoint.getId(), endpoint.getServerId(), endpoint.getName(),
                endpoint.getRoute(), endpoint.getRequestSchema(), endpoint.getResponseSchema(),
                endpoint.getResponseMode(), endpoint.getScriptLanguage(), endpoint.getScriptContent(),
                endpoint.getCreatedAt());
    }

    private void validateResponseMode(ResponseModeEnum responseMode, String scriptLanguage, String scriptContent) {
        if (responseMode != ResponseModeEnum.SCRIPT) {
            return;
        }
        Asserts.isTrue(StringUtils.isNotBlank(scriptLanguage) && StringUtils.isNotBlank(scriptContent),
                ScriptErrorCodeEnum.SCRIPT_REQUIRES_LANG_CONTENT);
        Asserts.isTrue(scriptEngineService.listSupportedLanguages().getLanguages().contains(scriptLanguage),
                ScriptErrorCodeEnum.SCRIPT_LANGUAGE_UNAVAILABLE, scriptLanguage);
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

    private void audit(ServerEntity server, EndpointEntity endpoint, AuditActionEnum action) {
        auditLogService.record(server.getWorkspaceId(), action, AuditResourceTypeEnum.ENDPOINT,
                endpoint.getId(), endpoint.getName());
    }
}
