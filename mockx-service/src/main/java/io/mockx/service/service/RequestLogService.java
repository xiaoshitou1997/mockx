package io.mockx.service.service;

import io.mockx.service.response.requestlog.GetRequestLogResp;
import org.apache.commons.lang3.StringUtils;
import io.mockx.service.config.RequestLogProperties;
import io.mockx.service.service.protocol.log.RequestLogStatusEnum;
import io.mockx.common.util.PageUtils;
import io.mockx.common.web.PageResp;
import io.mockx.service.request.requestlog.PageRequestLogsReq;
import io.mockx.service.response.requestlog.GetRequestLogSettingsResp;
import io.mockx.service.response.requestlog.PageRequestLogItem;
import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.entity.RequestLogEntity;
import io.mockx.service.entity.SceneEntity;
import io.mockx.service.entity.ServerEntity;
import io.mockx.common.error.Asserts;
import io.mockx.common.error.ServiceException;
import io.mockx.service.service.protocol.log.RequestLogEvent;
import io.mockx.service.service.protocol.log.RequestLogSink;
import io.mockx.service.repository.EndpointRepository;
import io.mockx.service.repository.RequestLogRepository;
import io.mockx.service.repository.SceneRepository;
import io.mockx.service.repository.ServerRepository;
import io.mockx.service.service.security.SecurityUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import io.mockx.service.exception.RequestLogErrorCodeEnum;
import io.mockx.service.exception.WorkspaceErrorCodeEnum;
import io.mockx.service.service.RequestLogPageQuery;

import io.mockx.service.service.ServerService;
import io.mockx.service.service.WorkspaceService;

@Service
public class RequestLogService implements RequestLogSink {

    private static final Logger log = LoggerFactory.getLogger(RequestLogService.class);
    private static final String REDACTED = "***";

    private static final int MAXIMUM_PAGE_SIZE = PageUtils.MAX_PAGE_SIZE;

    private static final int MAXIMUM_RECENT_ROWS = 200;

    private final RequestLogRepository requestLogRepository;
    private final ThreadPoolTaskExecutor requestLogExecutor;
    private final ServerRepository serverRepository;
    private final EndpointRepository endpointRepository;
    private final SceneRepository sceneRepository;
    private final ServerService serverService;
    private final WorkspaceService workspaceService;
    private final RequestLogProperties requestLogProperties;

    public RequestLogService(RequestLogRepository requestLogRepository,
                             ThreadPoolTaskExecutor requestLogExecutor,
                             ServerRepository serverRepository,
                             EndpointRepository endpointRepository,
                             SceneRepository sceneRepository,
                             ServerService serverService,
                             WorkspaceService workspaceService,
                             RequestLogProperties requestLogProperties) {
        this.requestLogRepository = requestLogRepository;
        this.requestLogExecutor = requestLogExecutor;
        this.serverRepository = serverRepository;
        this.endpointRepository = endpointRepository;
        this.sceneRepository = sceneRepository;
        this.serverService = serverService;
        this.workspaceService = workspaceService;
        this.requestLogProperties = requestLogProperties;
    }

    @Transactional(readOnly = true)
    public PageResp<PageRequestLogItem> pageByServer(RequestLogPageQuery query) {
        if (serverService != null) {
            serverService.getOrThrow(query.serverId());
        }
        PageRequest pageable = PageUtils.of(query.pageNumber(), query.pageSize(),
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id")));
        var result = query.endpointId() != null
                ? requestLogRepository.findByServerIdAndEndpointIdOrderByCreatedAtDesc(query.serverId(), query.endpointId(), pageable)
                : query.status() != null
                        ? requestLogRepository.findByServerIdAndStatusOrderByCreatedAtDesc(query.serverId(),
                                query.status(), pageable)
                        : requestLogRepository.findByServerIdOrderByCreatedAtDesc(query.serverId(), pageable);
        return PageResp.of(result.getNumber() + 1, result.getSize(), result.getTotalElements(),
                toRows(result.getContent()));
    }

    @Transactional(readOnly = true)
    public PageResp<PageRequestLogItem> page(Long workspaceId, PageRequestLogsReq query) {
        Long scopedWorkspaceId = requireWorkspace(workspaceId);
        PageRequest pageable = PageUtils.of(query.safePageNumber(), query.safePageSize(),
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id")));
        var result = requestLogRepository.findAll(baseSpecification(scopedWorkspaceId, query, true), pageable);
        return PageResp.of(result.getNumber() + 1, result.getSize(), result.getTotalElements(),
                toRows(result.getContent()));
    }



    @Transactional(readOnly = true)
    public Map<String, Long> stats(Long workspaceId, PageRequestLogsReq query) {
        Long scopedWorkspaceId = requireWorkspace(workspaceId);
        Specification<RequestLogEntity> specification = baseSpecification(scopedWorkspaceId, query, false);
        Map<String, Long> result = new LinkedHashMap<>();
        for (RequestLogStatusEnum status : RequestLogStatusEnum.values()) {
            result.put(status.name(), requestLogRepository.count(specification.and((root, criteriaQuery, builder) ->
                    builder.equal(root.get("status"), status))));
        }
        return result;
    }

    
    private Specification<RequestLogEntity> baseSpecification(Long scopedWorkspaceId, PageRequestLogsReq query,
                                                              boolean withStatus) {
        return (root, criteriaQuery, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (scopedWorkspaceId != null) {
                predicates.add(builder.equal(root.get("workspaceId"), scopedWorkspaceId));
            }
            if (query.getServerId() != null) {
                predicates.add(builder.equal(root.get("serverId"), query.getServerId()));
            }
            if (query.getEndpointId() != null) {
                predicates.add(builder.equal(root.get("endpointId"), query.getEndpointId()));
            }
            if (query.getProtocol() != null) {
                predicates.add(builder.equal(root.get("protocol"), query.getProtocol()));
            }
            if (withStatus && query.getStatus() != null) {
                predicates.add(builder.equal(root.get("status"), query.getStatus()));
            }
            if (StringUtils.isNotBlank(query.getTraceId())) {
                predicates.add(builder.like(builder.lower(root.get("traceId")), contains(query.getTraceId())));
            }
            if (StringUtils.isNotBlank(query.getKeyword())) {
                String keyword = contains(query.getKeyword());
                predicates.add(builder.or(
                        builder.like(builder.lower(root.get("serverName")), keyword),
                        builder.like(builder.lower(root.get("endpointName")), keyword),
                        builder.like(builder.lower(root.get("sceneName")), keyword),
                        builder.like(builder.lower(root.get("errorMessage")), keyword)));
            }
            if (query.getFrom() != null) {
                predicates.add(builder.greaterThanOrEqualTo(root.get("createdAt"), query.getFrom()));
            }
            if (query.getTo() != null) {
                predicates.add(builder.lessThanOrEqualTo(root.get("createdAt"), query.getTo()));
            }
            return builder.and(predicates.toArray(new Predicate[0]));
        };
    }

    @Transactional(readOnly = true)
    public GetRequestLogResp getInWorkspace(Long workspaceId, long id) {
        Long scopedWorkspaceId = requireWorkspace(workspaceId);
        RequestLogEntity entity = getEntity(id);
        Asserts.isTrue(scopedWorkspaceId == null || Objects.equals(scopedWorkspaceId, entity.getWorkspaceId()),
                RequestLogErrorCodeEnum.REQUEST_LOG_FORBIDDEN);
        return new GetRequestLogResp(entity.getId(), entity.getTraceId(), entity.getServerId(), entity.getWorkspaceId(), entity.getServerName(), entity.getEndpointId(), entity.getEndpointName(), entity.getSceneId(), entity.getSceneName(), isServerAvailable(entity.getServerId()), entity.getProtocol().name(), entity.getRequestPayload(), entity.getResponsePayload(), entity.getStatus().name(), entity.getErrorMessage(), entity.getDurationMs(), entity.getCreatedAt());
    }

    @Transactional(readOnly = true)
    public GetRequestLogResp getForServer(long serverId, long id) {
        if (serverService != null) {
            serverService.getOrThrow(serverId);
        }
        RequestLogEntity entity = getEntity(id);
        Asserts.isTrue(Objects.equals(serverId, entity.getServerId()), RequestLogErrorCodeEnum.REQUEST_LOG_NOT_FOUND);
        return new GetRequestLogResp(entity.getId(), entity.getTraceId(), entity.getServerId(), entity.getWorkspaceId(), entity.getServerName(), entity.getEndpointId(), entity.getEndpointName(), entity.getSceneId(), entity.getSceneName(), true, entity.getProtocol().name(), entity.getRequestPayload(), entity.getResponsePayload(), entity.getStatus().name(), entity.getErrorMessage(), entity.getDurationMs(), entity.getCreatedAt());
    }

    public GetRequestLogSettingsResp getSettings() {
        return new GetRequestLogSettingsResp(requestLogProperties.getRetentionHours(), MAXIMUM_PAGE_SIZE);
    }

    @Transactional(readOnly = true)
    public PageRequestLogItem find(long id) {
        return requestLogRepository.findById(id)
                .map(entity -> toResponse(entity, isServerAvailable(entity.getServerId())))
                .orElse(null);
    }

    @Transactional(readOnly = true)
    public List<PageRequestLogItem> listRecent(long serverId, int limit) {
        if (serverService != null) {
            serverService.getOrThrow(serverId);
        }
        int safeLimit = Math.min(Math.max(limit, 1), MAXIMUM_RECENT_ROWS);
        return requestLogRepository
                .findByServerIdOrderByCreatedAtDesc(serverId,
                        PageRequest.of(0, safeLimit, Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"))))
                .stream().map(entity -> toResponse(entity, true)).collect(Collectors.toList());
    }

    private PageRequestLogItem toResponse(RequestLogEntity entity, boolean serverAvailable) {
        return new PageRequestLogItem(entity.getId(), entity.getTraceId(), entity.getServerId(),
                entity.getWorkspaceId(), entity.getServerName(), entity.getEndpointId(), entity.getEndpointName(),
                entity.getSceneId(), entity.getSceneName(), serverAvailable, entity.getProtocol().name(),
                entity.getRequestPayload(), entity.getResponsePayload(), entity.getStatus().name(),
                entity.getErrorMessage(), entity.getDurationMs(), entity.getCreatedAt());
    }

    @Override
    public void record(RequestLogEvent event) {
        try {
            requestLogExecutor.execute(() -> persist(event));
        } catch (TaskRejectedException e) {
            log.warn("RequestLog queue full, log dropped: traceId={}", event.getTraceId());
        }
    }

    private void persist(RequestLogEvent event) {
        try {
            RequestLogEntity entity = new RequestLogEntity();
            entity.setTraceId(event.getTraceId());
            entity.setServerId(event.getServerId());
            enrichResourceSnapshot(entity, event);
            entity.setEndpointId(event.getEndpointId());
            entity.setSceneId(event.getSceneId());
            entity.setProtocol(event.getProtocol());
            entity.setRequestPayload(sanitizeMap(event.getRequestPayload()));
            entity.setResponsePayload(sanitizeMap(event.getResponsePayload()));
            entity.setStatus(event.getStatus());
            entity.setErrorMessage(event.getErrorMessage());
            entity.setDurationMs(event.getDurationMs());
            requestLogRepository.save(entity);
        } catch (Exception e) {
            log.warn("RequestLog write failed: traceId={}", event.getTraceId(), e);
        }
    }

    private void enrichResourceSnapshot(RequestLogEntity entity, RequestLogEvent event) {
        if (serverRepository == null) {
            return;
        }
        ServerEntity server = serverRepository.findById(event.getServerId()).orElse(null);
        if (server != null) {
            entity.setWorkspaceId(server.getWorkspaceId());
            entity.setServerName(server.getName());
        }
        if (endpointRepository != null && event.getEndpointId() != null) {
            EndpointEntity endpoint = endpointRepository.findById(event.getEndpointId()).orElse(null);
            if (endpoint != null) {
                entity.setEndpointName(endpoint.getName());
            }
        }
        if (sceneRepository != null && event.getSceneId() != null) {
            SceneEntity scene = sceneRepository.findById(event.getSceneId()).orElse(null);
            if (scene != null) {
                entity.setSceneName(scene.getName());
            }
        }
    }

    private Long requireWorkspace(Long workspaceId) {
        if (SecurityUtils.isAdmin()) {
            return workspaceId;
        }
        Asserts.isTrue(workspaceId != null, WorkspaceErrorCodeEnum.WORKSPACE_REQUIRED);
        workspaceService.requireRead(workspaceId);
        return workspaceId;
    }

    private RequestLogEntity getEntity(long id) {
        return Asserts.notNull(requestLogRepository.findById(id).orElse(null),
                RequestLogErrorCodeEnum.REQUEST_LOG_NOT_FOUND);
    }

    private List<PageRequestLogItem> toRows(List<RequestLogEntity> entities) {
        Set<Long> availableServerIds = new HashSet<>();
        if (serverRepository != null) {
            List<Long> serverIds = entities.stream().map(RequestLogEntity::getServerId)
                    .filter(Objects::nonNull).distinct().collect(Collectors.toList());
            serverRepository.findAllById(serverIds).forEach(server -> availableServerIds.add(server.getId()));
        }
        return entities.stream().map(entity -> toResponse(entity,
                serverRepository == null || availableServerIds.contains(entity.getServerId())))
                .collect(Collectors.toList());
    }

    private boolean isServerAvailable(Long serverId) {
        return serverRepository == null || serverRepository.existsById(serverId);
    }

    private String contains(String value) {
        return "%" + value.trim().toLowerCase(Locale.ROOT) + "%";
    }

    private Map<String, Object> sanitizeMap(Map<String, Object> payload) {
        if (payload == null) {
            return null;
        }
        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : payload.entrySet()) {
            result.put(entry.getKey(), isSensitive(entry.getKey()) ? REDACTED : sanitize(entry.getValue()));
        }
        return result;
    }

    private Object sanitize(Object value) {
        if (value instanceof Map<?, ?>) {
            Map<String, Object> result = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
                String key = String.valueOf(entry.getKey());
                result.put(key, isSensitive(key) ? REDACTED : sanitize(entry.getValue()));
            }
            return result;
        }
        if (value instanceof Iterable<?>) {
            List<Object> result = new ArrayList<>();
            for (Object item : (Iterable<?>) value) {
                result.add(sanitize(item));
            }
            return result;
        }
        return value;
    }

    private boolean isSensitive(String key) {
        String normalized = key.toLowerCase(Locale.ROOT).replace("-", "_");
        return normalized.contains("password") || normalized.contains("secret")
                || normalized.contains("token") || normalized.contains("authorization")
                || normalized.equals("cookie") || normalized.equals("set_cookie")
                || normalized.contains("private_key");
    }

    @Transactional
    public int cleanupExpired(Instant before) {
        return requestLogRepository.deleteOlderThan(before);
    }
}
