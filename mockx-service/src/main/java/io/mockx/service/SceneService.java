package io.mockx.service;

import io.mockx.exception.BizException;
import io.mockx.exception.ErrorCode;
import io.mockx.enums.Protocol;
import io.mockx.enums.AuditAction;
import io.mockx.enums.AuditResourceType;
import io.mockx.dto.PageResult;
import io.mockx.dto.scene.CreateSceneRequest;
import io.mockx.dto.scene.SceneView;
import io.mockx.dto.scene.UpdateSceneRequest;
import io.mockx.entity.EndpointEntity;
import io.mockx.entity.SceneEntity;
import io.mockx.entity.ServerEntity;
import io.mockx.repository.SceneRepository;
import io.mockx.util.MatchUtils;
import io.mockx.util.PageUtils;
import org.springframework.data.domain.Page;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Map;
import java.util.Collections;
import java.util.stream.Collectors;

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
                        ServerManager serverManager) {
        this(sceneRepository, endpointService, serverService, serverManager, null);
    }

    @Autowired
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

    public SceneEntity getOrThrow(Long id) {
        SceneEntity scene = sceneRepository.findById(id)
                .orElseThrow(() -> BizException.of(ErrorCode.SCENE_NOT_FOUND));
        endpointService.getOrThrow(scene.getEndpointId());
        return scene;
    }

    private SceneEntity getWritableOrThrow(Long id) {
        SceneEntity scene = sceneRepository.findById(id)
                .orElseThrow(() -> BizException.of(ErrorCode.SCENE_NOT_FOUND));
        endpointService.getWritableOrThrow(scene.getEndpointId());
        return scene;
    }

    @Transactional
    public SceneView create(Long endpointId, CreateSceneRequest request) {
        EndpointEntity endpoint = endpointService.getWritableOrThrow(endpointId);
        ServerEntity server = serverService.getWritableOrThrow(endpoint.getServerId());
        validateSchemaFields(endpoint, request.getCondition(), request.getResponsePayload());
        ensureNoDuplicateCondition(endpointId, request.getCondition(), null);

        SceneEntity scene = new SceneEntity();
        scene.setEndpointId(endpointId);
        scene.setName(request.getName());
        scene.setCondition(request.getCondition());
        scene.setResponsePayload(request.getResponsePayload());
        scene.setPriority(request.getPriority() == null ? 0 : request.getPriority());
        sceneRepository.save(scene);
        audit(server, scene, AuditAction.CREATE);
        afterCommit(() -> serverManager.apply(server));
        return toView(scene);
    }

    @Transactional
    public SceneView update(Long id, UpdateSceneRequest request) {
        SceneEntity scene = getWritableOrThrow(id);
        EndpointEntity endpoint = endpointService.getWritableOrThrow(scene.getEndpointId());
        ServerEntity server = serverService.getWritableOrThrow(endpoint.getServerId());
        validateSchemaFields(endpoint, request.getCondition(), request.getResponsePayload());
        ensureNoDuplicateCondition(scene.getEndpointId(), request.getCondition(), id);

        scene.setName(request.getName());
        scene.setCondition(request.getCondition());
        scene.setResponsePayload(request.getResponsePayload());
        scene.setPriority(request.getPriority() == null ? 0 : request.getPriority());
        sceneRepository.save(scene);
        audit(server, scene, AuditAction.UPDATE);
        afterCommit(() -> serverManager.apply(server));
        return toView(scene);
    }

    @Transactional
    public void delete(Long id) {
        SceneEntity scene = getWritableOrThrow(id);
        EndpointEntity endpoint = endpointService.getWritableOrThrow(scene.getEndpointId());
        ServerEntity server = serverService.getWritableOrThrow(endpoint.getServerId());
        audit(server, scene, AuditAction.DELETE);
        sceneRepository.deleteById(id);
        afterCommit(() -> serverManager.apply(server));
    }

    // readOnly 事务：PostgreSQL 下 @Lob 列（oid）的读取要求非 auto-commit 连接
    @Transactional(readOnly = true)
    public SceneView get(Long id) {
        SceneEntity scene = getOrThrow(id);
        return toView(scene);
    }

    @Transactional(readOnly = true)
    public List<SceneView> listByEndpoint(Long endpointId) {
        endpointService.getOrThrow(endpointId);
        return sceneRepository.findByEndpointIdOrderByIdAsc(endpointId)
                .stream().map(this::toView).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public PageResult<SceneView> pageByEndpoint(Long endpointId, long page, long size) {
        endpointService.getOrThrow(endpointId);
        Pageable pageable = PageUtils.of(page, size,
                Sort.by(Sort.Direction.DESC, "priority").and(Sort.by(Sort.Direction.ASC, "id")));
        Page<SceneEntity> result = sceneRepository.findByEndpointId(endpointId, pageable);
        return new PageResult<>(result.getTotalElements(), page, size,
                result.getContent().stream().map(this::toView).collect(Collectors.toList()));
    }

    /**
     * 同 Endpoint 下 condition canonical 相同即视为重复，拒绝。
     * 语义重叠不可判定，由运行期 id 升序首命中兜底。
     */
    private void ensureNoDuplicateCondition(Long endpointId, Map<String, Object> condition, Long excludeId) {
        String conditionCanonical = MatchUtils.canonicalCondition(condition);
        for (SceneEntity other : sceneRepository.findByEndpointIdOrderByIdAsc(endpointId)) {
            if (excludeId != null && excludeId.equals(other.getId())) {
                continue;
            }
            if (MatchUtils.canonicalCondition(other.getCondition()).equals(conditionCanonical)) {
                throw BizException.of(ErrorCode.SCENE_MATCH_CONFLICT);
            }
        }
    }

    private void validateSchemaFields(EndpointEntity endpoint, Map<String, Object> condition,
                                      Map<String, Object> responsePayload) {
        Protocol protocol = serverService.getOrThrow(endpoint.getServerId()).getProtocol();
        Map<String, Object> requestSchema = safeMap(endpoint.getRequestSchema());
        Map<String, Object> responseSchema = safeMap(endpoint.getResponseSchema());
        Map<String, Object> requestCondition = safeMap(condition);

        switch (protocol) {
            case HTTP:
            case WEBSOCKET:
                validateFields(safeMap(requestCondition.get("query_params")), fields(requestSchema.get("queryParams")));
                validateFields(safeMap(requestCondition.get("headers")), fields(requestSchema.get("headers")));
                validateFields(safeMap(requestCondition.get("body")), fields(safeMap(requestSchema.get("body")).get("properties")));
                validateFields(safeMap(safeMap(responsePayload).get("body")),
                        fields(safeMap(responseSchema.get("body")).get("properties")));
                break;
            case SNMP:
                validateFields(safeMap(requestCondition.get("value")),
                        fields(requestSchema.get("values")));
                validateFields(responsePayload,
                        fields(responseSchema.get("properties")));
                break;
            case DIAMETER:
                validateFields(safeMap(requestCondition.get("avps")),
                        fields(safeMap(requestSchema.get("avps")).get("properties")));
                validateFields(safeMap(responsePayload.get("avps")),
                        fields(safeMap(responseSchema.get("avps")).get("properties")));
                break;
            case COAP:
                validateFields(safeMap(requestCondition.get("body")),
                        fields(safeMap(requestSchema.get("body")).get("properties")));
                validateFields(safeMap(responsePayload.get("body")),
                        fields(safeMap(responseSchema.get("body")).get("properties")));
                break;
            case SMPP:
                validateFields(requestCondition, fields(requestSchema.get("properties")));
                validateFields(safeMap(responsePayload), fields(responseSchema.get("properties")));
                break;
            case LDAP:
                validateFields(requestCondition, fields(requestSchema.get("properties")));
                validateFields(safeMap(responsePayload), fields(responseSchema.get("properties")));
                break;
            case RADIUS:
                validateFields(safeMap(requestCondition.get("attributes")),
                        fields(requestSchema.get("attributes")));
                validateFields(safeMap(responsePayload), fields(responseSchema.get("properties")));
                break;
            default:
                break;
        }
    }

    private void validateFields(Map<String, Object> values, Map<String, Map<String, Object>> fields) {
        if (fields.isEmpty()) {
            return;
        }
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            Map<String, Object> field = fields.get(entry.getKey());
            if (field == null) {
                throw BizException.ofArgs(ErrorCode.SCHEMA_VIOLATION, entry.getKey());
            }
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

    public SceneView toView(SceneEntity scene) {
        return new SceneView(scene.getId(), scene.getEndpointId(), scene.getName(),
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

    private void audit(ServerEntity server, SceneEntity scene, AuditAction action) {
        if (auditLogService != null) {
            auditLogService.record(server.getWorkspaceId(), action, AuditResourceType.SCENE,
                    scene.getId(), scene.getName());
        }
    }
}
