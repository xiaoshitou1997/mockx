package io.mockx.service;

import org.apache.commons.lang3.StringUtils;
import io.mockx.protocol.log.RequestLogStatus;
import io.mockx.util.PageUtils;
import io.mockx.dto.PageResult;
import io.mockx.dto.requestlog.RequestLogQuery;
import io.mockx.dto.requestlog.RequestLogSettingsView;
import io.mockx.dto.requestlog.RequestLogView;
import io.mockx.entity.EndpointEntity;
import io.mockx.entity.RequestLogEntity;
import io.mockx.entity.SceneEntity;
import io.mockx.entity.ServerEntity;
import io.mockx.exception.BizException;
import io.mockx.exception.ErrorCode;
import io.mockx.protocol.log.RequestLogEvent;
import io.mockx.protocol.log.RequestLogSink;
import io.mockx.repository.EndpointRepository;
import io.mockx.repository.RequestLogRepository;
import io.mockx.repository.SceneRepository;
import io.mockx.repository.ServerRepository;
import io.mockx.security.SecurityUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.criteria.Predicate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class RequestLogService implements RequestLogSink {

    private static final Logger log = LoggerFactory.getLogger(RequestLogService.class);
    private static final String REDACTED = "***";
    private static final int MAXIMUM_PAGE_SIZE = 100;

    private final RequestLogRepository requestLogRepository;
    private final ThreadPoolTaskExecutor requestLogExecutor;
    private final ServerRepository serverRepository;
    private final EndpointRepository endpointRepository;
    private final SceneRepository sceneRepository;
    private final ServerService serverService;
    private final WorkspaceService workspaceService;

    @Value("${mockx.request-log.retention-hours:168}")
    private int retentionHours;

    public RequestLogService(RequestLogRepository requestLogRepository,
                             ThreadPoolTaskExecutor requestLogExecutor) {
        this(requestLogRepository, requestLogExecutor, null, null, null, null, null);
    }

    @Autowired
    public RequestLogService(RequestLogRepository requestLogRepository,
                             ThreadPoolTaskExecutor requestLogExecutor,
                             ServerRepository serverRepository,
                             EndpointRepository endpointRepository,
                             SceneRepository sceneRepository,
                             ServerService serverService,
                             WorkspaceService workspaceService) {
        this.requestLogRepository = requestLogRepository;
        this.requestLogExecutor = requestLogExecutor;
        this.serverRepository = serverRepository;
        this.endpointRepository = endpointRepository;
        this.sceneRepository = sceneRepository;
        this.serverService = serverService;
        this.workspaceService = workspaceService;
    }

    @Scheduled(fixedRate = 3600000)
    @Transactional
    public void cleanupOldLogs() {
        LocalDateTime before = LocalDateTime.now().minusHours(retentionHours);
        int deleted = requestLogRepository.deleteOlderThan(before);
        if (deleted > 0) {
            log.info("清理过期请求日志: 删除 {} 条 (retention={}h)", deleted, retentionHours);
        }
    }

    // readOnly 事务：PostgreSQL 下 @Lob 列（oid）的读取要求非 auto-commit 连接
    @Transactional(readOnly = true)
    public PageResult<RequestLogView> pageByServer(long serverId, long page, long size, String status, Long endpointId) {
        if (serverService != null) {
            serverService.getOrThrow(serverId);
        }
        PageRequest pageable = PageUtils.of(page, size,
                Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<RequestLogEntity> result;
        if (endpointId != null) {
            result = requestLogRepository.findByServerIdAndEndpointIdOrderByCreatedAtDesc(serverId, endpointId, pageable);
        } else if (StringUtils.isNotBlank(status)) {
            result = requestLogRepository.findByServerIdAndStatusOrderByCreatedAtDesc(serverId,
                    RequestLogStatus.valueOf(status), pageable);
        } else {
            result = requestLogRepository.findByServerIdOrderByCreatedAtDesc(serverId, pageable);
        }
        List<RequestLogView> views = toViews(result.getContent());
        return new PageResult<>(result.getTotalElements(), page, size, views);
    }

    @Transactional(readOnly = true)
    public PageResult<RequestLogView> page(Long workspaceId, RequestLogQuery query) {
        Long scopedWorkspaceId = requireWorkspace(workspaceId);
        int safeSize = (int) Math.min(Math.max(query.getSize(), 1), MAXIMUM_PAGE_SIZE);
        long safePage = Math.max(query.getPage(), 1);
        PageRequest pageable = PageRequest.of((int) (safePage - 1), safeSize,
                Sort.by(Sort.Direction.DESC, "createdAt"));
        Specification<RequestLogEntity> specification = (root, criteriaQuery, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (scopedWorkspaceId != null) predicates.add(builder.equal(root.get("workspaceId"), scopedWorkspaceId));
            if (query.getServerId() != null) predicates.add(builder.equal(root.get("serverId"), query.getServerId()));
            if (query.getEndpointId() != null) predicates.add(builder.equal(root.get("endpointId"), query.getEndpointId()));
            if (query.getProtocol() != null) predicates.add(builder.equal(root.get("protocol"), query.getProtocol()));
            if (query.getStatus() != null) predicates.add(builder.equal(root.get("status"), query.getStatus()));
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
            if (query.getFrom() != null) predicates.add(builder.greaterThanOrEqualTo(root.get("createdAt"), query.getFrom()));
            if (query.getTo() != null) predicates.add(builder.lessThanOrEqualTo(root.get("createdAt"), query.getTo()));
            return builder.and(predicates.toArray(new Predicate[0]));
        };
        Page<RequestLogEntity> result = requestLogRepository.findAll(specification, pageable);
        return new PageResult<>(result.getTotalElements(), safePage, safeSize, toViews(result.getContent()));
    }

    @Transactional(readOnly = true)
    public RequestLogView getInWorkspace(Long workspaceId, long id) {
        Long scopedWorkspaceId = requireWorkspace(workspaceId);
        RequestLogEntity entity = getEntity(id);
        if (scopedWorkspaceId != null && !Objects.equals(scopedWorkspaceId, entity.getWorkspaceId())) {
            throw BizException.of(ErrorCode.FORBIDDEN);
        }
        return toView(entity, serverAvailable(entity.getServerId()));
    }

    @Transactional(readOnly = true)
    public RequestLogView getForServer(long serverId, long id) {
        if (serverService != null) {
            serverService.getOrThrow(serverId);
        }
        RequestLogEntity entity = getEntity(id);
        if (!Objects.equals(serverId, entity.getServerId())) {
            throw BizException.of(ErrorCode.REQUEST_LOG_NOT_FOUND);
        }
        return toView(entity, true);
    }

    public RequestLogSettingsView settings() {
        return new RequestLogSettingsView(retentionHours, MAXIMUM_PAGE_SIZE);
    }

    @Transactional(readOnly = true)
    public RequestLogView get(long id) {
        return requestLogRepository.findById(id)
                .map(entity -> toView(entity, serverAvailable(entity.getServerId())))
                .orElse(null);
    }

    @Transactional(readOnly = true)
    public List<RequestLogView> recent(long serverId, int limit) {
        if (serverService != null) {
            serverService.getOrThrow(serverId);
        }
        int safeLimit = Math.min(Math.max(limit, 1), 200);
        return requestLogRepository
                .findByServerIdOrderByCreatedAtDesc(serverId,
                        PageRequest.of(0, safeLimit, Sort.by(Sort.Direction.DESC, "createdAt")))
                .stream().map(entity -> toView(entity, true)).collect(Collectors.toList());
    }

    private RequestLogView toView(RequestLogEntity entity, boolean serverAvailable) {
        return new RequestLogView(entity.getId(), entity.getTraceId(), entity.getServerId(),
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
            log.warn("RequestLog 队列已满，日志被丢弃: traceId={}", event.getTraceId());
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
            log.warn("RequestLog 写入失败: traceId={}", event.getTraceId(), e);
        }
    }

    private void enrichResourceSnapshot(RequestLogEntity entity, RequestLogEvent event) {
        if (serverRepository == null) return;
        ServerEntity server = serverRepository.findById(event.getServerId()).orElse(null);
        if (server != null) {
            entity.setWorkspaceId(server.getWorkspaceId());
            entity.setServerName(server.getName());
        }
        if (endpointRepository != null && event.getEndpointId() != null) {
            EndpointEntity endpoint = endpointRepository.findById(event.getEndpointId()).orElse(null);
            if (endpoint != null) entity.setEndpointName(endpoint.getName());
        }
        if (sceneRepository != null && event.getSceneId() != null) {
            SceneEntity scene = sceneRepository.findById(event.getSceneId()).orElse(null);
            if (scene != null) entity.setSceneName(scene.getName());
        }
    }

    private Long requireWorkspace(Long workspaceId) {
        if (SecurityUtils.isAdmin()) return workspaceId;
        if (workspaceId == null) throw BizException.of(ErrorCode.WORKSPACE_REQUIRED);
        workspaceService.requireRead(workspaceId);
        return workspaceId;
    }

    private RequestLogEntity getEntity(long id) {
        return requestLogRepository.findById(id)
                .orElseThrow(() -> BizException.of(ErrorCode.REQUEST_LOG_NOT_FOUND));
    }

    private List<RequestLogView> toViews(List<RequestLogEntity> entities) {
        Set<Long> availableServerIds = new HashSet<>();
        if (serverRepository != null) {
            List<Long> serverIds = entities.stream().map(RequestLogEntity::getServerId)
                    .filter(Objects::nonNull).distinct().collect(Collectors.toList());
            serverRepository.findAllById(serverIds).forEach(server -> availableServerIds.add(server.getId()));
        }
        return entities.stream().map(entity -> toView(entity,
                serverRepository == null || availableServerIds.contains(entity.getServerId())))
                .collect(Collectors.toList());
    }

    private boolean serverAvailable(Long serverId) {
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
            result.put(entry.getKey(), sensitive(entry.getKey()) ? REDACTED : sanitize(entry.getValue()));
        }
        return result;
    }

    private Object sanitize(Object value) {
        if (value instanceof Map<?, ?>) {
            Map<String, Object> result = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
                String key = String.valueOf(entry.getKey());
                result.put(key, sensitive(key) ? REDACTED : sanitize(entry.getValue()));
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

    private boolean sensitive(String key) {
        String normalized = key.toLowerCase(Locale.ROOT).replace("-", "_");
        return normalized.contains("password") || normalized.contains("secret")
                || normalized.contains("token") || normalized.contains("authorization")
                || normalized.equals("cookie") || normalized.equals("set_cookie")
                || normalized.contains("private_key");
    }
}
