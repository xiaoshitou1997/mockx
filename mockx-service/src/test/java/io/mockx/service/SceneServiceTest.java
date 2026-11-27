package io.mockx.service;

import org.springframework.data.domain.Sort;
import java.util.Optional;
import java.util.Collections;
import java.util.Arrays;
import io.mockx.entity.EndpointEntity;
import io.mockx.dto.scene.CreateSceneRequest;
import io.mockx.dto.scene.SceneView;
import io.mockx.common.web.Page;
import io.mockx.common.error.ServiceException;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.entity.SceneEntity;
import io.mockx.entity.ServerEntity;
import io.mockx.enums.Protocol;
import io.mockx.enums.AuditAction;
import io.mockx.enums.AuditResourceType;
import io.mockx.repository.SceneRepository;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SceneServiceTest {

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

    private ServerEntity server(long id, Protocol protocol) {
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
        ServerEntity server = server(1L, Protocol.SMPP);
        when(endpointService.getWritableOrThrow(1L)).thenReturn(endpoint);
        when(serverService.getWritableOrThrow(1L)).thenReturn(server);
        when(serverService.getOrThrow(1L)).thenReturn(server);
        when(sceneRepository.findByEndpointIdOrderByIdAsc(1L)).thenReturn(Collections.emptyList());
        when(sceneRepository.save(any(SceneEntity.class))).thenAnswer(inv -> {
            SceneEntity s = inv.getArgument(0); s.setId(5L); return s;
        });

        CreateSceneRequest request = new CreateSceneRequest();
        request.setName("sc"); request.setCondition(mapOf("env", "dev")); request.setResponsePayload(mapOf("payload", "x"));
        SceneView view = service().create(1L, request);

        assertEquals(5L, view.getId());
        assertEquals("sc", view.getName());
        verify(serverManager).apply(server);
        verify(auditLogService).record(5L, AuditAction.CREATE, AuditResourceType.SCENE, 5L, "sc");
    }

    @Test
    void createRejectsDuplicateCondition() {
        EndpointEntity endpoint = endpoint(1L, 1L, null, null);
        ServerEntity server = server(1L, Protocol.SMPP);
        when(endpointService.getWritableOrThrow(1L)).thenReturn(endpoint);
        when(serverService.getWritableOrThrow(1L)).thenReturn(server);
        when(serverService.getOrThrow(1L)).thenReturn(server);
        SceneEntity existing = new SceneEntity();
        existing.setId(9L); existing.setCondition(mapOf("env", "prod"));
        when(sceneRepository.findByEndpointIdOrderByIdAsc(1L)).thenReturn(Collections.singletonList(existing));

        CreateSceneRequest request = new CreateSceneRequest();
        request.setName("sc"); request.setCondition(mapOf("env", "prod")); request.setResponsePayload(mapOf("p", 1));
        ServiceException e = assertThrows(ServiceException.class, () -> service().create(1L, request));
        assertEquals(MockxErrorCodeEnum.SCENE_MATCH_CONFLICT, e.getErrorCode());
    }

    @Test
    void createRejectsUndefinedBodyFieldAgainstSchema() {
        Map<String, Object> requestSchema = bodySchema("name");
        EndpointEntity endpoint = endpoint(1L, 1L, requestSchema, null);
        ServerEntity server = server(1L, Protocol.HTTP);
        when(endpointService.getWritableOrThrow(1L)).thenReturn(endpoint);
        when(serverService.getWritableOrThrow(1L)).thenReturn(server);
        when(serverService.getOrThrow(1L)).thenReturn(server);

        CreateSceneRequest req = new CreateSceneRequest();
        req.setName("bad"); req.setCondition(mapOf("body", mapOf("unknown_field", 1))); req.setResponsePayload(mapOf("body", mapOf()));
        ServiceException e = assertThrows(ServiceException.class, () -> service().create(1L, req));
        assertEquals(MockxErrorCodeEnum.SCHEMA_VIOLATION, e.getErrorCode());
    }

    @Test
    void createAllowsSchemaConformingNestedBody() {
        Map<String, Object> requestSchema = bodySchema("name");
        EndpointEntity endpoint = endpoint(1L, 1L, requestSchema, null);
        ServerEntity server = server(1L, Protocol.HTTP);
        when(endpointService.getWritableOrThrow(1L)).thenReturn(endpoint);
        when(serverService.getWritableOrThrow(1L)).thenReturn(server);
        when(serverService.getOrThrow(1L)).thenReturn(server);
        when(sceneRepository.findByEndpointIdOrderByIdAsc(1L)).thenReturn(Collections.emptyList());
        when(sceneRepository.save(any(SceneEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        CreateSceneRequest req = new CreateSceneRequest();
        req.setName("ok"); req.setCondition(mapOf("body", mapOf("name", "alice"))); req.setResponsePayload(mapOf("payload", 1));
        SceneView view = service().create(1L, req);
        assertEquals("ok", view.getName());
        verify(serverManager).apply(server);
    }

    @Test
    void createRejectsUndefinedQueryParamField() {
        Map<String, Object> requestSchema = new LinkedHashMap<>();
        requestSchema.put("queryParams", Arrays.asList(mapOf("name", "env", "type", "string")));
        EndpointEntity endpoint = endpoint(1L, 1L, requestSchema, null);
        ServerEntity server = server(1L, Protocol.HTTP);
        when(endpointService.getWritableOrThrow(1L)).thenReturn(endpoint);
        when(serverService.getWritableOrThrow(1L)).thenReturn(server);
        when(serverService.getOrThrow(1L)).thenReturn(server);

        CreateSceneRequest req = new CreateSceneRequest();
        req.setName("bad"); req.setCondition(mapOf("query_params", mapOf("bogus", 1))); req.setResponsePayload(mapOf("payload", 1));
        ServiceException e = assertThrows(ServiceException.class, () -> service().create(1L, req));
        assertEquals(MockxErrorCodeEnum.SCHEMA_VIOLATION, e.getErrorCode());
    }

    @Test
    void getThrowsWhenSceneMissing() {
        when(sceneRepository.findById(7L)).thenReturn(Optional.empty());
        ServiceException e = assertThrows(ServiceException.class, () -> service().get(7L));
        assertEquals(MockxErrorCodeEnum.SCENE_NOT_FOUND, e.getErrorCode());
    }

    @Test
    void deleteRemovesAndAppliesServer() {
        SceneEntity scene = new SceneEntity();
        scene.setId(3L); scene.setEndpointId(1L); scene.setName("obsolete");
        EndpointEntity endpoint = endpoint(1L, 1L, null, null);
        ServerEntity server = server(1L, Protocol.SMPP);
        when(sceneRepository.findById(3L)).thenReturn(Optional.of(scene));
        when(endpointService.getWritableOrThrow(1L)).thenReturn(endpoint);
        when(serverService.getWritableOrThrow(1L)).thenReturn(server);

        service().delete(3L);

        verify(sceneRepository).deleteById(3L);
        verify(serverManager).apply(server);
        verify(auditLogService).record(5L, AuditAction.DELETE, AuditResourceType.SCENE, 3L, "obsolete");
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

        Page<SceneView> result = service().pageByEndpoint(1L, 1, 10);

        assertEquals(50, result.getRows().get(0).getPriority());
        verify(sceneRepository).findByEndpointId(1L, pageable);
    }

    private static Map<String, Object> mapOf(Object... entries) {
        Map<String, Object> r = new LinkedHashMap<>();
        for (int i = 0; i < entries.length; i += 2) r.put((String) entries[i], entries[i + 1]);
        return r;
    }
}
