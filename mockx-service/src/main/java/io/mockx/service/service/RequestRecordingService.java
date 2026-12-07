package io.mockx.service.service;

import io.mockx.service.response.server.RecordAllRequestsResponse;
import io.mockx.service.response.requestlog.RecordRequestResponse;
import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.entity.RequestLogEntity;
import io.mockx.service.entity.SceneEntity;
import io.mockx.service.enums.ResponseModeEnum;
import io.mockx.common.error.Asserts;
import io.mockx.service.repository.EndpointRepository;
import io.mockx.service.repository.RequestLogRepository;
import io.mockx.service.repository.SceneRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

import java.util.ArrayList;
import io.mockx.service.exception.RequestLogErrorCodeEnum;

import io.mockx.service.service.ServerManager;
import io.mockx.service.service.ServerService;

@Service
public class RequestRecordingService {

    private static final Logger log = LoggerFactory.getLogger(RequestRecordingService.class);

    private static final String RECORDED_SCENE_PREFIX = "recorded-";

    private static final int MAX_BATCH_LOGS = 500;

    private static final String DEFAULT_ENDPOINT_NAME = "endpoint";

    private final RequestLogRepository requestLogRepository;
    private final EndpointRepository endpointRepository;
    private final SceneRepository sceneRepository;
    private final ServerService serverService;
    private final ServerManager serverManager;

    public RequestRecordingService(RequestLogRepository requestLogRepository, EndpointRepository endpointRepository,
                                   SceneRepository sceneRepository, ServerService serverService, ServerManager serverManager) {
        this.requestLogRepository = requestLogRepository;
        this.endpointRepository = endpointRepository;
        this.sceneRepository = sceneRepository;
        this.serverService = serverService;
        this.serverManager = serverManager;
    }

    @Transactional
    public RecordRequestResponse record(long serverId, long requestLogId) {
        serverService.getWritableOrThrow(serverId);
        RequestLogEntity log = Asserts.notNull(requestLogRepository.findById(requestLogId).orElse(null),
                RequestLogErrorCodeEnum.REQUEST_LOG_NOT_FOUND);
        Asserts.isTrue(Long.valueOf(serverId).equals(log.getServerId()),
                RequestLogErrorCodeEnum.ONLY_RECORD_OWN_SERVER);
        RecordRequestResponse recorded = recordSingle(serverId, log);
        applyAfterCommit(serverId);
        return recorded;
    }

    @Transactional
    public RecordAllRequestsResponse recordAll(long serverId, int maxScenes) {
        serverService.getWritableOrThrow(serverId);
        List<RequestLogEntity> logs = requestLogRepository
                .findByServerIdOrderByCreatedAtDesc(serverId,
                        PageRequest.of(0, Math.min(maxScenes * 3, MAX_BATCH_LOGS),
                                Sort.by(Sort.Direction.DESC, "createdAt")))
                .getContent();
        Map<Map<String, Object>, List<SceneEntity>> existingByRoute = existingScenesByRoute(serverId);
        int created = 0;
        for (RequestLogEntity requestLog : logs) {
            if (created >= maxScenes) {
                break;
            }
            try {
                Object route = requestLog.getRequestPayload() != null ? requestLog.getRequestPayload().get("route") : null;
                if (!(route instanceof Map<?, ?>)) {
                    continue;
                }
                Map<String, Object> routeMap = new LinkedHashMap<>((Map<String, Object>) route);
                String sceneName = RECORDED_SCENE_PREFIX + requestLog.getId();
                boolean alreadyExists = existingByRoute.getOrDefault(routeMap, List.of()).stream()
                        .anyMatch(sc -> sceneName.equals(sc.getName()));
                if (alreadyExists) {
                    continue;
                }
                recordSingle(serverId, requestLog);
                created++;
            } catch (Exception e) {
                log.warn("recordAll skip log {}: {}", requestLog.getId(), e.getMessage());
            }
        }
        if (created > 0) {
            applyAfterCommit(serverId);
        }
        return new RecordAllRequestsResponse(created);
    }

    private void applyAfterCommit(long serverId) {
        Runnable apply = () -> serverManager.apply(serverService.getOrThrow(serverId));
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            apply.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                apply.run();
            }
        });
    }

    private Map<Map<String, Object>, List<SceneEntity>> existingScenesByRoute(long serverId) {
        List<EndpointEntity> endpoints = endpointRepository.findByServerIdOrderByIdDesc(serverId);
        if (endpoints.isEmpty()) {
            return Map.of();
        }
        List<Long> endpointIds = endpoints.stream().map(EndpointEntity::getId).collect(Collectors.toList());
        List<SceneEntity> scenes = sceneRepository.findByEndpointIdInOrderByIdAsc(endpointIds);
        Map<Long, EndpointEntity> endpointById = endpoints.stream()
                .collect(Collectors.toMap(EndpointEntity::getId, ep -> ep));
        Map<Map<String, Object>, List<SceneEntity>> result = new LinkedHashMap<>();
        for (SceneEntity scene : scenes) {
            EndpointEntity endpoint = endpointById.get(scene.getEndpointId());
            if (endpoint == null) {
                continue;
            }
            result.computeIfAbsent(endpoint.getRoute(), key -> new ArrayList<>()).add(scene);
        }
        return result;
    }

    private RecordRequestResponse recordSingle(long serverId, RequestLogEntity log) {
        Map<String, Object> route = routeOf(log);
        EndpointEntity endpoint = findOrCreateEndpoint(serverId, route);
        SceneEntity scene = new SceneEntity();
        scene.setEndpointId(endpoint.getId());
        scene.setName(RECORDED_SCENE_PREFIX + log.getId());
        scene.setCondition(conditionOf(log));
        scene.setResponsePayload(log.getResponsePayload());
        sceneRepository.save(scene);
        return new RecordRequestResponse(endpoint.getId(), scene.getId());
    }

    private EndpointEntity findOrCreateEndpoint(long serverId, Map<String, Object> route) {
        for (EndpointEntity item : endpointRepository.findByServerIdOrderByIdDesc(serverId)) {
            if (route.equals(item.getRoute())) {
                return item;
            }
        }
        return createEndpoint(serverId, route);
    }

    private EndpointEntity createEndpoint(long serverId, Map<String, Object> route) {
        EndpointEntity endpoint = new EndpointEntity();
        endpoint.setServerId(serverId);
        endpoint.setName(endpointName(route));
        endpoint.setRoute(route);
        endpoint.setResponseMode(ResponseModeEnum.SCENE);
        return endpointRepository.save(endpoint);
    }

    private String endpointName(Map<String, Object> route) {
        StringBuilder sb = new StringBuilder();
        for (Object value : route.values()) {
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(value);
        }
        return sb.length() == 0 ? DEFAULT_ENDPOINT_NAME : sb.toString();
    }

    private Map<String, Object> routeOf(RequestLogEntity log) {
        Object route = log.getRequestPayload().get("route");
        Asserts.isTrue(route instanceof Map<?, ?>, RequestLogErrorCodeEnum.NO_RECORDABLE_ROUTE);
        Map<String, Object> result = new LinkedHashMap<>();
        result.putAll((Map<String, Object>) route);
        return result;
    }

    private Map<String, Object> conditionOf(RequestLogEntity log) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("route", routeOf(log));
        Object query = log.getRequestPayload().get("query_params");
        if (query instanceof Map<?, ?> && !((Map<?, ?>) query).isEmpty()) {
            result.put("query_params", query);
        }
        Object body = log.getRequestPayload().get("body");
        if (body != null) {
            result.put("body", body);
        }
        return result;
    }
}
