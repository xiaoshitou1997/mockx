package io.mockx.service;

import io.mockx.dto.requestlog.RecordedStub;
import io.mockx.entity.EndpointEntity;
import io.mockx.entity.RequestLogEntity;
import io.mockx.entity.SceneEntity;
import io.mockx.enums.ResponseMode;
import io.mockx.common.error.ServiceException;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.repository.EndpointRepository;
import io.mockx.repository.RequestLogRepository;
import io.mockx.repository.SceneRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

import java.util.ArrayList;
@Service
public class RequestRecordingService {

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
    public RecordedStub record(long serverId, long requestLogId) {
        serverService.getWritableOrThrow(serverId);
        RequestLogEntity log = requestLogRepository.findById(requestLogId)
                .orElseThrow(() -> new ServiceException(MockxErrorCodeEnum.REQUEST_LOG_NOT_FOUND));
        if (!Long.valueOf(serverId).equals(log.getServerId())) {
            throw new ServiceException(MockxErrorCodeEnum.ONLY_RECORD_OWN_SERVER);
        }
        return recordSingle(serverId, log);
    }

    @Transactional
    public int recordAll(long serverId, int maxScenes) {
        serverService.getWritableOrThrow(serverId);
        List<RequestLogEntity> logs = requestLogRepository
                .findByServerIdOrderByCreatedAtDesc(serverId,
                        org.springframework.data.domain.PageRequest.of(0, Math.min(maxScenes * 3, 500),
                                Sort.by(Sort.Direction.DESC, "createdAt")))
                .getContent();
        // Batch fetch replaces per-iteration single queries (standard clause 22: eliminate N+1); existence checks are done purely by in-memory comparison
        Map<Map<String, Object>, List<SceneEntity>> existingByRoute = existingScenesByRoute(serverId);
        int created = 0;
        for (RequestLogEntity log : logs) {
            if (created >= maxScenes) break;
            try {
                Object route = log.getRequestPayload() != null ? log.getRequestPayload().get("route") : null;
                if (!(route instanceof Map<?, ?>)) continue;
                Map<String, Object> routeMap = new LinkedHashMap<>((Map<String, Object>) route);
                String sceneName = "recorded-" + log.getId();
                boolean alreadyExists = existingByRoute.getOrDefault(routeMap, List.of()).stream()
                        .anyMatch(sc -> sceneName.equals(sc.getName()));
                if (alreadyExists) continue;
                recordSingle(serverId, log);
                created++;
            } catch (Exception e) {
                // A single failed recording is logged as a business failure and the loop continues (standard clause 16: no silent degradation), without aborting the whole batch
                org.slf4j.LoggerFactory.getLogger(RequestRecordingService.class)
                        .warn("recordAll skip log {}: {}", log.getId(), e.getMessage());
            }
        }
        if (created > 0) {
            serverManager.apply(serverService.getOrThrow(serverId));
        }
        return created;
    }

    /** Fetches recorded scenes for server endpoints grouped by route, in one batched query. */
    private Map<Map<String, Object>, List<SceneEntity>> existingScenesByRoute(long serverId) {
        List<EndpointEntity> endpoints = endpointRepository.findByServerIdOrderByIdDesc(serverId);
        if (endpoints.isEmpty()) return Map.of();
        List<Long> endpointIds = endpoints.stream().map(EndpointEntity::getId).collect(java.util.stream.Collectors.toList());
        List<SceneEntity> scenes = sceneRepository.findByEndpointIdInOrderByIdAsc(endpointIds);
        Map<Long, EndpointEntity> endpointById = endpoints.stream()
                .collect(java.util.stream.Collectors.toMap(EndpointEntity::getId, ep -> ep));
        Map<Map<String, Object>, List<SceneEntity>> result = new LinkedHashMap<>();
        for (SceneEntity scene : scenes) {
            EndpointEntity endpoint = endpointById.get(scene.getEndpointId());
            if (endpoint == null) continue;
            result.computeIfAbsent(endpoint.getRoute(), key -> new ArrayList<>()).add(scene);
        }
        return result;
    }

    private RecordedStub recordSingle(long serverId, RequestLogEntity log) {
        Map<String, Object> route = routeOf(log);
        EndpointEntity endpoint = endpointRepository.findByServerIdOrderByIdDesc(serverId).stream()
                .filter(item -> route.equals(item.getRoute()))
                .findFirst().orElseGet(() -> createEndpoint(serverId, route));
        SceneEntity scene = new SceneEntity();
        scene.setEndpointId(endpoint.getId());
        scene.setName("recorded-" + log.getId());
        scene.setCondition(conditionOf(log));
        scene.setResponsePayload(log.getResponsePayload());
        sceneRepository.save(scene);
        serverManager.apply(serverService.getOrThrow(serverId));
        return new RecordedStub(endpoint.getId(), scene.getId());
    }

    private EndpointEntity createEndpoint(long serverId, Map<String, Object> route) {
        EndpointEntity endpoint = new EndpointEntity();
        endpoint.setServerId(serverId);
        endpoint.setName(endpointName(route));
        endpoint.setRoute(route);
        endpoint.setResponseMode(ResponseMode.SCENE);
        return endpointRepository.save(endpoint);
    }

    private String endpointName(Map<String, Object> route) {
        StringBuilder sb = new StringBuilder();
        for (Object value : route.values()) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(value);
        }
        return sb.length() == 0 ? "endpoint" : sb.toString();
    }

    private Map<String, Object> routeOf(RequestLogEntity log) {
        Object route = log.getRequestPayload().get("route");
        if (!(route instanceof Map<?, ?>)) {
            throw new ServiceException(MockxErrorCodeEnum.NO_RECORDABLE_ROUTE);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.putAll((Map<String, Object>) route);
        return result;
    }

    private Map<String, Object> conditionOf(RequestLogEntity log) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("route", routeOf(log));
        Object query = log.getRequestPayload().get("query_params");
        if (query instanceof Map<?, ?> && !((Map<?, ?>) query).isEmpty()) result.put("query_params", query);
        Object body = log.getRequestPayload().get("body");
        if (body != null) result.put("body", body);
        return result;
    }
}
