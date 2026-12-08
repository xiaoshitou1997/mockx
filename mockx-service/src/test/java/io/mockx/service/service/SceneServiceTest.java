package io.mockx.service.service;
import io.mockx.service.response.scene.CreateSceneResponse;
import org.junit.jupiter.api.BeforeAll;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.SerializationFeature;
import io.mockx.common.util.JsonUtils;
import io.mockx.common.util.MatchUtils;

import org.springframework.data.domain.Sort;
import java.util.Optional;
import java.util.Collections;
import java.util.Arrays;
import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.request.scene.CreateSceneRequest;
import io.mockx.service.response.scene.PageSceneResponseItem;
import io.mockx.common.web.Page;
import io.mockx.common.error.ServiceException;
import io.mockx.service.entity.SceneEntity;
import io.mockx.service.entity.ServerEntity;
import io.mockx.service.enums.ProtocolEnum;
import io.mockx.service.enums.AuditActionEnum;
import io.mockx.service.enums.AuditResourceTypeEnum;
import io.mockx.service.repository.SceneRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.Set;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import io.mockx.service.exception.SceneErrorCodeEnum;
import io.mockx.service.service.AuditLogService;
import io.mockx.service.service.EndpointService;
import io.mockx.service.service.SceneService;
import io.mockx.service.service.ServerManager;
import io.mockx.service.service.ServerService;

@ExtendWith(MockitoExtension.class)
class SceneServiceTest {
    @BeforeAll
    static void initMappers() {
        JsonMapper mapper = JsonMapper.builder()
                .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
                .build();
        JsonUtils.setMapperForTesting(mapper);
        MatchUtils.setMapperForTesting(mapper);
    }

    @Mock SceneRepository sceneRepository;
    @Mock EndpointService endpointService;
    @Mock ServerService serverService;
    @Mock ServerManager serverManager;
    @Mock AuditLogService auditLogService;

    private SceneService service() {
        return new SceneService(sceneRepository, endpointService, serverService, serverManager, auditLogService);
    }

    private EndpointEntity endpoint(long id, long serverId, Map<String, Object> requestSchema, Map<String, Object> responseSchema) {
        EndpointEntity e = new EndpointEntity();
        e.setId(id); e.setServerId(serverId); e.setRequestSchema(requestSchema); e.setResponseSchema(responseSchema);
        return e;
    }

    private ServerEntity server(long id, ProtocolEnum protocol) {
        ServerEntity s = new ServerEntity();
        s.setId(id); s.setProtocol(protocol); s.setWorkspaceId(5L);
        return s;
    }

    private static Map<String, Object> bodySchema(String... nestedProps) {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("body", mapOf("type", "object", "properties", Arrays.asList(mapOf("name", nestedProps[0], "type", "string"))));
        return schema;
    }

    @Test
    void createForNonHttpServerSkipsSchemaValidation() {
        EndpointEntity endpoint = endpoint(1L, 1L, null, null);
        ServerEntity server = server(1L, ProtocolEnum.SMPP);
        when(endpointService.getWritableOrThrow(1L)).thenReturn(endpoint);
        when(serverService.getWritableOrThrow(1L)).thenReturn(server);
        when(serverService.getOrThrow(1L)).thenReturn(server);
        when(sceneRepository.findByEndpointIdOrderByIdAsc(1L)).thenReturn(Collections.emptyList());
        when(sceneRepository.save(any(SceneEntity.class))).thenAnswer(inv -> {
            SceneEntity s = inv.getArgument(0); s.setId(5L); return s;
        });

        CreateSceneRequest request = new CreateSceneRequest();
        request.setName("sc"); request.setCondition(mapOf("env", "dev")); request.setResponsePayload(mapOf("payload", "x"));
        CreateSceneResponse view = service().create(1L, request);

        assertThat(view.getId()).isEqualTo(5L);
        org.mockito.ArgumentCaptor<SceneEntity> saved = org.mockito.ArgumentCaptor.forClass(SceneEntity.class);
        verify(sceneRepository).save(saved.capture());
        assertThat(saved.getValue().getName()).isEqualTo("sc");
        verify(serverManager).apply(server);
        verify(auditLogService).record(5L, AuditActionEnum.CREATE, AuditResourceTypeEnum.SCENE, 5L, "sc");
    }

    @Test
    void createRejectsDuplicateCondition() {
        EndpointEntity endpoint = endpoint(1L, 1L, null, null);
        ServerEntity server = server(1L, ProtocolEnum.SMPP);
        when(endpointService.getWritableOrThrow(1L)).thenReturn(endpoint);
        when(serverService.getWritableOrThrow(1L)).thenReturn(server);
        when(serverService.getOrThrow(1L)).thenReturn(server);
        SceneEntity existing = new SceneEntity();
        existing.setId(9L); existing.setCondition(mapOf("env", "prod"));
        when(sceneRepository.findByEndpointIdOrderByIdAsc(1L)).thenReturn(Collections.singletonList(existing));

        CreateSceneRequest request = new CreateSceneRequest();
        request.setName("sc"); request.setCondition(mapOf("env", "prod")); request.setResponsePayload(mapOf("p", 1));
        ServiceException e = catchThrowableOfType(() -> service().create(1L, request), ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(SceneErrorCodeEnum.SCENE_MATCH_CONFLICT);
    }

    @Test
    void createRejectsUndefinedBodyFieldAgainstSchema() {
        Map<String, Object> requestSchema = bodySchema("name");
        EndpointEntity endpoint = endpoint(1L, 1L, requestSchema, null);
        ServerEntity server = server(1L, ProtocolEnum.HTTP);
        when(endpointService.getWritableOrThrow(1L)).thenReturn(endpoint);
        when(serverService.getWritableOrThrow(1L)).thenReturn(server);
        when(serverService.getOrThrow(1L)).thenReturn(server);

        CreateSceneRequest req = new CreateSceneRequest();
        req.setName("bad"); req.setCondition(mapOf("body", mapOf("unknown_field", 1))); req.setResponsePayload(mapOf("body", mapOf()));
        ServiceException e = catchThrowableOfType(() -> service().create(1L, req), ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(SceneErrorCodeEnum.SCHEMA_VIOLATION);
    }

    @Test
    void createAllowsSchemaConformingNestedBody() {
        Map<String, Object> requestSchema = bodySchema("name");
        EndpointEntity endpoint = endpoint(1L, 1L, requestSchema, null);
        ServerEntity server = server(1L, ProtocolEnum.HTTP);
        when(endpointService.getWritableOrThrow(1L)).thenReturn(endpoint);
        when(serverService.getWritableOrThrow(1L)).thenReturn(server);
        when(serverService.getOrThrow(1L)).thenReturn(server);
        when(sceneRepository.findByEndpointIdOrderByIdAsc(1L)).thenReturn(Collections.emptyList());
        when(sceneRepository.save(any(SceneEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        CreateSceneRequest req = new CreateSceneRequest();
        req.setName("ok"); req.setCondition(mapOf("body", mapOf("name", "alice"))); req.setResponsePayload(mapOf("payload", 1));
        CreateSceneResponse view = service().create(1L, req);
        org.mockito.ArgumentCaptor<SceneEntity> saved = org.mockito.ArgumentCaptor.forClass(SceneEntity.class);
        verify(sceneRepository).save(saved.capture());
        assertThat(saved.getValue().getName()).isEqualTo("ok");
        verify(serverManager).apply(server);
    }

    @Test
    void createRejectsUndefinedQueryParamField() {
        Map<String, Object> requestSchema = new LinkedHashMap<>();
        requestSchema.put("queryParams", Arrays.asList(mapOf("name", "env", "type", "string")));
        EndpointEntity endpoint = endpoint(1L, 1L, requestSchema, null);
        ServerEntity server = server(1L, ProtocolEnum.HTTP);
        when(endpointService.getWritableOrThrow(1L)).thenReturn(endpoint);
        when(serverService.getWritableOrThrow(1L)).thenReturn(server);
        when(serverService.getOrThrow(1L)).thenReturn(server);

        CreateSceneRequest req = new CreateSceneRequest();
        req.setName("bad"); req.setCondition(mapOf("query_params", mapOf("bogus", 1))); req.setResponsePayload(mapOf("payload", 1));
        ServiceException e = catchThrowableOfType(() -> service().create(1L, req), ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(SceneErrorCodeEnum.SCHEMA_VIOLATION);
    }

    @Test
    void getThrowsWhenSceneMissing() {
        when(sceneRepository.findById(7L)).thenReturn(Optional.empty());
        ServiceException e = catchThrowableOfType(() -> service().get(7L), ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(SceneErrorCodeEnum.SCENE_NOT_FOUND);
    }

    @Test
    void deleteRemovesAndAppliesServer() {
        SceneEntity scene = new SceneEntity();
        scene.setId(3L); scene.setEndpointId(1L); scene.setName("obsolete");
        EndpointEntity endpoint = endpoint(1L, 1L, null, null);
        ServerEntity server = server(1L, ProtocolEnum.SMPP);
        when(sceneRepository.findById(3L)).thenReturn(Optional.of(scene));
        when(endpointService.getWritableOrThrow(1L)).thenReturn(endpoint);
        when(serverService.getWritableOrThrow(1L)).thenReturn(server);

        service().delete(3L);

        verify(sceneRepository).deleteById(3L);
        verify(serverManager).apply(server);
        verify(auditLogService).record(5L, AuditActionEnum.DELETE, AuditResourceTypeEnum.SCENE, 3L, "obsolete");
    }

    @Test
    void pageOrdersScenesLikeRuntimeSelection() {
        when(endpointService.getOrThrow(1L)).thenReturn(endpoint(1L, 1L, null, null));
        PageRequest pageable = PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "priority")
                .and(Sort.by(Sort.Direction.ASC, "id")));
        SceneEntity scene = new SceneEntity();
        scene.setId(2L);
        scene.setEndpointId(1L);
        scene.setName("high");
        scene.setPriority(50);
        when(sceneRepository.findByEndpointId(1L, pageable))
                .thenReturn(new PageImpl<>(Collections.singletonList(scene), pageable, 1));

        Page<PageSceneResponseItem> result = service().pageByEndpoint(1L, 1, 10);

        assertThat(result.items().get(0).getPriority()).isEqualTo(50);
        verify(sceneRepository).findByEndpointId(1L, pageable);
    }

    private static Map<String, Object> mapOf(Object... entries) {
        Map<String, Object> r = new LinkedHashMap<>();
        for (int i = 0; i < entries.length; i += 2) r.put((String) entries[i], entries[i + 1]);
        return r;
    }
}
