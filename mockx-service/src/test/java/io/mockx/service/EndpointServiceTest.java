package io.mockx.service;

import io.mockx.enums.Protocol;
import io.mockx.enums.AuditAction;
import io.mockx.enums.AuditResourceType;
import io.mockx.dto.endpoint.CreateEndpointRequest;
import io.mockx.dto.endpoint.EndpointView;
import io.mockx.dto.endpoint.UpdateEndpointRequest;
import io.mockx.enums.ResponseMode;
import io.mockx.common.error.ServiceException;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.entity.EndpointEntity;
import io.mockx.entity.ServerEntity;
import io.mockx.repository.EndpointRepository;
import io.mockx.repository.SceneRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Arrays;
import java.util.List;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EndpointServiceTest {

    @Mock EndpointRepository endpointRepository;
    @Mock SceneRepository sceneRepository;
    @Mock ServerService serverService;
    @Mock ServerManager serverManager;
    @Mock ScriptEngineService scriptEngineService;
    @Mock AuditLogService auditLogService;

    private EndpointService service() {
        return new EndpointService(endpointRepository, sceneRepository, serverService, serverManager,
                scriptEngineService, auditLogService);
    }

    private ServerEntity httpServer() {
        ServerEntity s = new ServerEntity();
        s.setId(1L); s.setProtocol(Protocol.HTTP); s.setWorkspaceId(5L);
        return s;
    }

    private CreateEndpointRequest sceneRequest(String name, Map<String, Object> route) {
        CreateEndpointRequest r = new CreateEndpointRequest(name, route, null, null, ResponseMode.SCENE, null, null);
        return r;
    }

    private static Map<String, Object> mapOf(Object... entries) {
        Map<String, Object> r = new LinkedHashMap<>();
        for (int i = 0; i < entries.length; i += 2) r.put((String) entries[i], entries[i + 1]);
        return r;
    }

    @Test
    void createSceneModeSavesAndApplies() {
        ServerEntity server = httpServer();
        when(serverService.getWritableOrThrow(1L)).thenReturn(server);
        when(endpointRepository.findByServerIdOrderByIdDesc(1L)).thenReturn(Collections.emptyList());
        when(endpointRepository.save(any(EndpointEntity.class))).thenAnswer(inv -> {
            EndpointEntity e = inv.getArgument(0); e.setId(4L); return e;
        });

        EndpointView view = service().create(1L, sceneRequest("ep", mapOf("method", "POST", "path", "/a")));

        assertEquals(4L, view.getId());
        assertEquals(ResponseMode.SCENE, view.getResponseMode());
        verify(serverManager).apply(server);
        verify(auditLogService).record(5L, AuditAction.CREATE, AuditResourceType.ENDPOINT, 4L, "ep");
        verify(serverService).markRestartRequired(server);
    }

    @Test
    void createThrowsOnRouteConflict() {
        ServerEntity server = httpServer();
        when(serverService.getWritableOrThrow(1L)).thenReturn(server);
        EndpointEntity other = new EndpointEntity();
        other.setId(9L); other.setRoute(mapOf("method", "POST", "path", "/a"));
        when(endpointRepository.findByServerIdOrderByIdDesc(1L)).thenReturn(Collections.singletonList(other));

        ServiceException e = assertThrows(ServiceException.class, () -> service().create(1L, sceneRequest("ep", mapOf("method", "POST", "path", "/a"))));
        assertEquals(MockxErrorCodeEnum.ROUTE_CONFLICT, e.getErrorCode());
    }

    @Test
    void createScriptModeRequiresLanguageAndContent() {
        ServerEntity server = httpServer();
        when(serverService.getWritableOrThrow(1L)).thenReturn(server);
        when(endpointRepository.findByServerIdOrderByIdDesc(1L)).thenReturn(Collections.emptyList());

        CreateEndpointRequest r = new CreateEndpointRequest("s", mapOf("path", "/s"), null, null, ResponseMode.SCRIPT, null, null);
        ServiceException e = assertThrows(ServiceException.class, () -> service().create(1L, r));
        assertEquals(MockxErrorCodeEnum.SCRIPT_REQUIRES_LANG_CONTENT, e.getErrorCode());
        verify(endpointRepository, never()).save(any());
    }

    @Test
    void createScriptModeRejectsUnsupportedLanguage() {
        ServerEntity server = httpServer();
        when(serverService.getWritableOrThrow(1L)).thenReturn(server);
        when(endpointRepository.findByServerIdOrderByIdDesc(1L)).thenReturn(Collections.emptyList());
        when(scriptEngineService.supportedLanguages()).thenReturn(Collections.singletonList("js"));

        CreateEndpointRequest r = new CreateEndpointRequest("s", mapOf("path", "/s"), null, null, ResponseMode.SCRIPT, "python", "x");
        ServiceException e = assertThrows(ServiceException.class, () -> service().create(1L, r));
        assertEquals(MockxErrorCodeEnum.SCRIPT_LANGUAGE_UNAVAILABLE, e.getErrorCode());
    }

    @Test
    void createScriptModeSavesWhenLanguageSupported() {
        ServerEntity server = httpServer();
        when(serverService.getWritableOrThrow(1L)).thenReturn(server);
        when(endpointRepository.findByServerIdOrderByIdDesc(1L)).thenReturn(Collections.emptyList());
        when(scriptEngineService.supportedLanguages()).thenReturn(Arrays.asList("js", "python"));
        when(endpointRepository.save(any(EndpointEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        CreateEndpointRequest r = new CreateEndpointRequest("s", mapOf("path", "/s"), null, null, ResponseMode.SCRIPT, "python", "print(1)");
        EndpointView view = service().create(1L, r);

        assertEquals("python", view.getScriptLanguage());
        assertEquals("print(1)", view.getScriptContent());
    }

    @Test
    void getThrowsWhenEndpointMissing() {
        when(endpointRepository.findById(7L)).thenReturn(Optional.empty());
        ServiceException e = assertThrows(ServiceException.class, () -> service().get(7L));
        assertEquals(MockxErrorCodeEnum.ENDPOINT_NOT_FOUND, e.getErrorCode());
    }

    @Test
    void listByServerMapsToViews() {
        when(serverService.getOrThrow(1L)).thenReturn(httpServer());
        EndpointEntity e = new EndpointEntity();
        e.setId(2L); e.setServerId(1L); e.setName("ep"); e.setRoute(mapOf("method", "POST", "path", "/a"));
        e.setResponseMode(ResponseMode.SCENE);
        when(endpointRepository.findByServerIdOrderByIdDesc(1L)).thenReturn(Collections.singletonList(e));

        List<EndpointView> views = service().listByServer(1L);

        assertEquals(1, views.size());
        assertEquals("ep", views.get(0).getName());
    }

    @Test
    void deleteRemovesScenesAndEndpoint() {
        EndpointEntity e = new EndpointEntity();
        e.setId(2L); e.setServerId(1L); e.setName("retired");
        ServerEntity server = httpServer();
        when(endpointRepository.findById(2L)).thenReturn(Optional.of(e));
        when(serverService.getWritableOrThrow(1L)).thenReturn(server);

        service().delete(2L);

        verify(sceneRepository).deleteByEndpointId(2L);
        verify(endpointRepository).deleteById(2L);
        verify(serverManager).apply(server);
        verify(auditLogService).record(5L, AuditAction.DELETE, AuditResourceType.ENDPOINT, 2L, "retired");
    }
}
