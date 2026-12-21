package io.mockx.service.service;

import io.mockx.service.response.scene.GetSceneResp;
import io.mockx.service.response.scene.CreateSceneResp;
import io.mockx.common.error.Asserts;
import io.mockx.service.entity.enums.ProtocolEnum;
import io.mockx.service.entity.enums.AuditActionEnum;
import io.mockx.service.entity.enums.AuditResourceTypeEnum;
import io.mockx.common.web.PageResp;
import io.mockx.service.request.scene.CreateSceneReq;
import io.mockx.service.request.scene.SceneDryRunReq;
import io.mockx.service.response.scene.CreateSceneResp;
import io.mockx.service.response.scene.PageSceneItem;
import io.mockx.service.response.scene.SceneDryRunResp;
import io.mockx.service.request.scene.UpdateSceneReq;
import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.entity.SceneEntity;
import io.mockx.service.entity.ServerEntity;
import io.mockx.service.repository.SceneRepository;
import io.mockx.service.service.protocol.match.SceneResolver;
import io.mockx.service.service.protocol.match.SceneSelection;
import io.mockx.common.util.MatchUtils;
import io.mockx.common.util.PageUtils;
import org.springframework.stereotype.Service;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Collections;
import java.util.stream.Collectors;
import io.mockx.service.exception.SceneErrorCodeEnum;
import io.mockx.service.service.AuditLogService;
import io.mockx.service.service.EndpointService;

import io.mockx.service.service.ServerManager;
import io.mockx.service.service.ServerService;

@Service
public class SceneService {

    private final SceneRepository sceneRepository;
    private final EndpointService endpointService;
    private final ServerService serverService;
    private final ServerManager serverManager;
    private final AuditLogService auditLogService;

    public SceneService(SceneRepository sceneRepository,
                        EndpointService endpointService,
                        ServerService serverService,
                        ServerManager serverManager,
                        AuditLogService auditLogService) {
        this.sceneRepository = sceneRepository;
        this.endpointService = endpointService;
        this.serverService = serverService;
        this.serverManager = serverManager;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public SceneEntity getOrThrow(Long id) {
        SceneEntity scene = Asserts.notNull(sceneRepository.findById(id).orElse(null),
                SceneErrorCodeEnum.SCENE_NOT_FOUND);
        endpointService.getOrThrow(scene.getEndpointId());
        return scene;
    }

    private SceneEntity getWritableOrThrow(Long id) {
        SceneEntity scene = Asserts.notNull(sceneRepository.findById(id).orElse(null),
                SceneErrorCodeEnum.SCENE_NOT_FOUND);
        endpointService.getWritableOrThrow(scene.getEndpointId());
        return scene;
    }

    @Transactional
    public CreateSceneResp create(Long endpointId, CreateSceneReq request) {
        EndpointEntity endpoint = endpointService.getWritableOrThrow(endpointId);
        ServerEntity server = serverService.getWritableOrThrow(endpoint.getServerId());
        request.setCondition(normalizeHttpCondition(server.getProtocol(), request.getCondition()));
        if (request.getCondition() == null || request.getCondition().isEmpty()) {
            request.setPriority(0); // 默认兜底场景恒最后匹配（SceneResolver 优先级降序，2026-12-21 delegate 实测默认 100 抢答）
        }
        validateSchemaFields(endpoint, request.getCondition(), request.getResponsePayload());
        ensureNoDuplicateCondition(endpointId, request.getCondition(), null);

        SceneEntity scene = new SceneEntity();
        scene.setEndpointId(endpointId);
        scene.setName(request.getName());
        scene.setCondition(request.getCondition());
        scene.setResponsePayload(request.getResponsePayload());
        scene.setPriority(request.getPriority() == null ? 0 : request.getPriority());
        sceneRepository.save(scene);
        audit(server, scene, AuditActionEnum.CREATE);
        afterCommit(() -> serverManager.apply(server));
        return new CreateSceneResp(scene.getId());
    }

    @Transactional
    public void update(Long id, UpdateSceneReq request) {
        SceneEntity scene = getWritableOrThrow(id);
        EndpointEntity endpoint = endpointService.getWritableOrThrow(scene.getEndpointId());
        ServerEntity server = serverService.getWritableOrThrow(endpoint.getServerId());
        request.setCondition(normalizeHttpCondition(server.getProtocol(), request.getCondition()));
        if (request.getCondition() == null || request.getCondition().isEmpty()) {
            request.setPriority(0); // 默认兜底场景恒最后匹配（SceneResolver 优先级降序，2026-12-21 delegate 实测默认 100 抢答）
        }
        validateSchemaFields(endpoint, request.getCondition(), request.getResponsePayload());
        ensureNoDuplicateCondition(scene.getEndpointId(), request.getCondition(), id);

        scene.setName(request.getName());
        scene.setCondition(request.getCondition());
        scene.setResponsePayload(request.getResponsePayload());
        scene.setPriority(request.getPriority() == null ? 0 : request.getPriority());
        sceneRepository.save(scene);
        audit(server, scene, AuditActionEnum.UPDATE);
        afterCommit(() -> serverManager.apply(server));
    }

    @Transactional
    public void delete(Long id) {
        SceneEntity scene = getWritableOrThrow(id);
        EndpointEntity endpoint = endpointService.getWritableOrThrow(scene.getEndpointId());
        ServerEntity server = serverService.getWritableOrThrow(endpoint.getServerId());
        audit(server, scene, AuditActionEnum.DELETE);
        sceneRepository.deleteById(id);
        afterCommit(() -> serverManager.apply(server));
    }

    @Transactional(readOnly = true)
    public GetSceneResp get(Long id) {
        SceneEntity scene = getOrThrow(id);
        return new GetSceneResp(scene.getId(), scene.getEndpointId(), scene.getName(), scene.getPriority(), scene.getCondition(), scene.getResponsePayload(), scene.getCreatedAt());
    }

    @Transactional(readOnly = true)
    public List<PageSceneItem> listByEndpoint(Long endpointId) {
        endpointService.getOrThrow(endpointId);
        return sceneRepository.findTop200ByEndpointIdOrderByIdAsc(endpointId)
                .stream().map(this::toResponse).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public Map<Long, List<PageSceneItem>> listByEndpoints(Collection<Long> endpointIds) {
        if (endpointIds == null || endpointIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, List<PageSceneItem>> result = new HashMap<>();
        for (SceneEntity scene : sceneRepository.findByEndpointIdInOrderByIdAsc(endpointIds)) {
            result.computeIfAbsent(scene.getEndpointId(), key -> new ArrayList<>()).add(toResponse(scene));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public PageResp<PageSceneItem> pageByEndpoint(Long endpointId, long page, long size) {
        endpointService.getOrThrow(endpointId);
        Pageable pageable = PageUtils.of(page, size,
                Sort.by(Sort.Direction.DESC, "priority").and(Sort.by(Sort.Direction.ASC, "id")));
        var result = sceneRepository.findByEndpointId(endpointId, pageable);
        return PageResp.of(result, this::toResponse);
    }



    @Transactional(readOnly = true)
    public SceneDryRunResp dryRun(Long endpointId, SceneDryRunReq request) {
        endpointService.getOrThrow(endpointId);
        List<SceneEntity> scenes = sceneRepository.findTop200ByEndpointIdOrderByIdAsc(endpointId);
        SceneSelection selection = SceneResolver.resolve(scenes, request.safePayload());
        if (!selection.hasScene()) {
            return SceneDryRunResp.miss();
        }
        return new SceneDryRunResp(true, selection.getScene().getId(), selection.getScene().getName());
    }

    /** HTTP 场景条件键归一（2026-12-21 delegate 实测：内置 agent 写 query，引擎与校验认 query_params）——单点容错，REST/agent/plan 对账共用。 */
    private Map<String, Object> normalizeHttpCondition(io.mockx.service.entity.enums.ProtocolEnum protocol, Map<String, Object> condition) {
        if (condition == null || protocol != io.mockx.service.entity.enums.ProtocolEnum.HTTP) {
            return condition;
        }
        if (condition.containsKey("query") && !condition.containsKey("query_params")) {
            Map<String, Object> normalized = new java.util.LinkedHashMap<>(condition);
            normalized.put("query_params", normalized.remove("query"));
            return normalized;
        }
        return condition;
    }

    private void ensureNoDuplicateCondition(Long endpointId, Map<String, Object> condition, Long excludeId) {
        String conditionCanonical = MatchUtils.canonicalCondition(condition);
        for (SceneEntity other : sceneRepository.findByEndpointIdOrderByIdAsc(endpointId)) {
            if (excludeId != null && excludeId.equals(other.getId())) {
                continue;
            }
            if (MatchUtils.canonicalCondition(other.getCondition()).equals(conditionCanonical)) {
                Asserts.isTrue(false, SceneErrorCodeEnum.SCENE_MATCH_CONFLICT);
            }
        }
    }

    private void validateSchemaFields(EndpointEntity endpoint, Map<String, Object> condition,
                                      Map<String, Object> responsePayload) {
        ProtocolEnum protocol = serverService.getOrThrow(endpoint.getServerId()).getProtocol();
        Map<String, Object> requestSchema = safeMap(endpoint.getRequestSchema());
        Map<String, Object> responseSchema = safeMap(endpoint.getResponseSchema());
        Map<String, Object> requestCondition = safeMap(condition);

        switch (protocol) {
            case HTTP:
            case WEBSOCKET:
                validateHttpFields(requestCondition, requestSchema, responsePayload, responseSchema);
                break;
            case SNMP:
                validateSnmpFields(requestCondition, requestSchema, responsePayload, responseSchema);
                break;
            case DIAMETER:
                validateAvpFields(requestCondition, requestSchema, responsePayload, responseSchema);
                break;
            case COAP:
                validateBodyFields(requestCondition, requestSchema, responsePayload, responseSchema);
                break;
            case SMPP:
            case LDAP:
                validateFlatFields(requestCondition, requestSchema, responsePayload, responseSchema);
                break;
            case RADIUS:
                validateRadiusFields(requestCondition, requestSchema, responsePayload, responseSchema);
                break;
            default:
                break;
        }
    }

    private void validateHttpFields(Map<String, Object> requestCondition, Map<String, Object> requestSchema,
                                     Map<String, Object> responsePayload, Map<String, Object> responseSchema) {
        validateFields(safeMap(requestCondition.get("query_params")), fields(requestSchema.get("queryParams")));
        validateFields(safeMap(requestCondition.get("headers")), fields(requestSchema.get("headers")));
        validateFields(safeMap(requestCondition.get("body")), fields(safeMap(requestSchema.get("body")).get("properties")));
        validateFields(safeMap(safeMap(responsePayload).get("body")),
                fields(safeMap(responseSchema.get("body")).get("properties")));
    }

    private void validateSnmpFields(Map<String, Object> requestCondition, Map<String, Object> requestSchema,
                                     Map<String, Object> responsePayload, Map<String, Object> responseSchema) {
        validateFields(safeMap(requestCondition.get("value")), fields(requestSchema.get("values")));
        validateFields(responsePayload, fields(responseSchema.get("properties")));
    }

    private void validateAvpFields(Map<String, Object> requestCondition, Map<String, Object> requestSchema,
                                    Map<String, Object> responsePayload, Map<String, Object> responseSchema) {
        validateFields(safeMap(requestCondition.get("avps")), fields(safeMap(requestSchema.get("avps")).get("properties")));
        validateFields(safeMap(responsePayload.get("avps")), fields(safeMap(responseSchema.get("avps")).get("properties")));
    }

    private void validateBodyFields(Map<String, Object> requestCondition, Map<String, Object> requestSchema,
                                     Map<String, Object> responsePayload, Map<String, Object> responseSchema) {
        validateFields(safeMap(requestCondition.get("body")), fields(safeMap(requestSchema.get("body")).get("properties")));
        validateFields(safeMap(responsePayload.get("body")), fields(safeMap(responseSchema.get("body")).get("properties")));
    }

    private void validateFlatFields(Map<String, Object> requestCondition, Map<String, Object> requestSchema,
                                     Map<String, Object> responsePayload, Map<String, Object> responseSchema) {
        validateFields(requestCondition, fields(requestSchema.get("properties")));
        validateFields(safeMap(responsePayload), fields(responseSchema.get("properties")));
    }

    private void validateRadiusFields(Map<String, Object> requestCondition, Map<String, Object> requestSchema,
                                      Map<String, Object> responsePayload, Map<String, Object> responseSchema) {
        validateFields(safeMap(requestCondition.get("attributes")), fields(requestSchema.get("attributes")));
        validateFields(safeMap(responsePayload), fields(responseSchema.get("properties")));
    }

    private void validateFields(Map<String, Object> values, Map<String, Map<String, Object>> fields) {
        if (fields.isEmpty()) {
            return;
        }
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            Map<String, Object> field = fields.get(entry.getKey());
            Asserts.notNull(field, SceneErrorCodeEnum.SCHEMA_VIOLATION, entry.getKey());
            if ("object".equals(field.get("type")) && entry.getValue() instanceof Map) {
                validateFields(safeMap(entry.getValue()), fields(field.get("properties")));
            }
        }
    }

    private Map<String, Map<String, Object>> fields(Object value) {
        if (!(value instanceof List)) {
            return Collections.emptyMap();
        }
        return ((List<?>) value).stream()
                .filter(Map.class::isInstance)
                .map(item -> safeMap(item))
                .filter(field -> field.get("name") instanceof String)
                .collect(Collectors.toMap(field -> (String) field.get("name"), field -> field, (left, right) -> left));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> safeMap(Object value) {
        return value instanceof Map ? (Map<String, Object>) value : Collections.emptyMap();
    }

    public PageSceneItem toResponse(SceneEntity scene) {
        return new PageSceneItem(scene.getId(), scene.getEndpointId(), scene.getName(),
                scene.getPriority(), scene.getCondition(), scene.getResponsePayload(), scene.getCreatedAt());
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

    private void audit(ServerEntity server, SceneEntity scene, AuditActionEnum action) {
        auditLogService.record(server.getWorkspaceId(), action, AuditResourceTypeEnum.SCENE,
                scene.getId(), scene.getName());
    }
}
