package io.mockx.service.service;
import io.mockx.service.response.endpoint.CreateEndpointResponse;
import io.mockx.service.response.script.ListScriptLanguagesResponse;
import io.mockx.service.response.endpoint.ListEndpointResponse;
import org.junit.jupiter.api.BeforeAll;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.SerializationFeature;
import io.mockx.common.util.JsonUtils;
import io.mockx.common.util.MatchUtils;

import io.mockx.service.enums.ProtocolEnum;
import io.mockx.service.enums.AuditActionEnum;
import io.mockx.service.enums.AuditResourceTypeEnum;
import io.mockx.service.request.endpoint.CreateEndpointRequest;
import io.mockx.service.response.endpoint.PageEndpointResponseItem;
import io.mockx.service.request.endpoint.UpdateEndpointRequest;
import io.mockx.service.enums.ResponseModeEnum;
import io.mockx.common.error.ServiceException;
import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.entity.ServerEntity;
import io.mockx.service.repository.EndpointRepository;
import io.mockx.service.repository.SceneRepository;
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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import io.mockx.service.exception.EndpointErrorCodeEnum;
import io.mockx.service.exception.ScriptErrorCodeEnum;
import io.mockx.service.service.AuditLogService;
import io.mockx.service.service.EndpointService;
import io.mockx.service.service.ScriptEngineService;
import io.mockx.service.service.ServerManager;
import io.mockx.service.service.ServerService;

@ExtendWith(MockitoExtension.class)
class EndpointServiceTest {
    @BeforeAll
    static void initMappers() {
        JsonMapper mapper = JsonMapper.builder()
                .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
                .build();
        JsonUtils.setMapperForTesting(mapper);
        MatchUtils.setMapperForTesting(mapper);
    }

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
        s.setId(1L); s.setProtocol(ProtocolEnum.HTTP); s.setWorkspaceId(5L);
        return s;
    }

    private CreateEndpointRequest sceneRequest(String name, Map<String, Object> route) {
        CreateEndpointRequest r = new CreateEndpointRequest(name, route, null, null, ResponseModeEnum.SCENE, null, null);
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

        CreateEndpointResponse view = service().create(1L, sceneRequest("ep", mapOf("method", "POST", "path", "/a")));

        assertThat(view.getId()).isEqualTo(4L);
        org.mockito.ArgumentCaptor<EndpointEntity> saved = org.mockito.ArgumentCaptor.forClass(EndpointEntity.class);
        verify(endpointRepository).save(saved.capture());
        assertThat(saved.getValue().getResponseMode()).isEqualTo(ResponseModeEnum.SCENE);
        verify(serverManager).apply(server);
        verify(auditLogService).record(5L, AuditActionEnum.CREATE, AuditResourceTypeEnum.ENDPOINT, 4L, "ep");
        verify(serverService).markRestartRequired(server);
    }

    @Test
    void createThrowsOnRouteConflict() {
        ServerEntity server = httpServer();
        when(serverService.getWritableOrThrow(1L)).thenReturn(server);
        EndpointEntity other = new EndpointEntity();
        other.setId(9L); other.setRoute(mapOf("method", "POST", "path", "/a"));
        when(endpointRepository.findByServerIdOrderByIdDesc(1L)).thenReturn(Collections.singletonList(other));

        ServiceException e = catchThrowableOfType(() -> service().create(1L, sceneRequest("ep", mapOf("method", "POST", "path", "/a"))), ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(EndpointErrorCodeEnum.ROUTE_CONFLICT);
    }

    @Test
    void createScriptModeRequiresLanguageAndContent() {
        ServerEntity server = httpServer();
        when(serverService.getWritableOrThrow(1L)).thenReturn(server);
        when(endpointRepository.findByServerIdOrderByIdDesc(1L)).thenReturn(Collections.emptyList());

        CreateEndpointRequest r = new CreateEndpointRequest("s", mapOf("path", "/s"), null, null, ResponseModeEnum.SCRIPT, null, null);
        ServiceException e = catchThrowableOfType(() -> service().create(1L, r), ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(ScriptErrorCodeEnum.SCRIPT_REQUIRES_LANG_CONTENT);
        verify(endpointRepository, never()).save(any());
    }

    @Test
    void createScriptModeRejectsUnsupportedLanguage() {
        ServerEntity server = httpServer();
        when(serverService.getWritableOrThrow(1L)).thenReturn(server);
        when(endpointRepository.findByServerIdOrderByIdDesc(1L)).thenReturn(Collections.emptyList());
        when(scriptEngineService.listSupportedLanguages()).thenReturn(new ListScriptLanguagesResponse(Collections.singletonList("js")));

        CreateEndpointRequest r = new CreateEndpointRequest("s", mapOf("path", "/s"), null, null, ResponseModeEnum.SCRIPT, "python", "x");
        ServiceException e = catchThrowableOfType(() -> service().create(1L, r), ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(ScriptErrorCodeEnum.SCRIPT_LANGUAGE_UNAVAILABLE);
    }

    @Test
    void createScriptModeSavesWhenLanguageSupported() {
        ServerEntity server = httpServer();
        when(serverService.getWritableOrThrow(1L)).thenReturn(server);
        when(endpointRepository.findByServerIdOrderByIdDesc(1L)).thenReturn(Collections.emptyList());
        when(scriptEngineService.listSupportedLanguages()).thenReturn(new ListScriptLanguagesResponse(Arrays.asList("js", "python")));
        when(endpointRepository.save(any(EndpointEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        CreateEndpointRequest r = new CreateEndpointRequest("s", mapOf("path", "/s"), null, null, ResponseModeEnum.SCRIPT, "python", "print(1)");
        CreateEndpointResponse view = service().create(1L, r);

        org.mockito.ArgumentCaptor<EndpointEntity> saved = org.mockito.ArgumentCaptor.forClass(EndpointEntity.class);
        verify(endpointRepository).save(saved.capture());
        assertThat(saved.getValue().getScriptLanguage()).isEqualTo("python");
        assertThat(saved.getValue().getScriptContent()).isEqualTo("print(1)");
    }

    @Test
    void getThrowsWhenEndpointMissing() {
        when(endpointRepository.findById(7L)).thenReturn(Optional.empty());
        ServiceException e = catchThrowableOfType(() -> service().get(7L), ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(EndpointErrorCodeEnum.ENDPOINT_NOT_FOUND);
    }

    @Test
    void listByServerMapsToViews() {
        when(serverService.getOrThrow(1L)).thenReturn(httpServer());
        EndpointEntity e = new EndpointEntity();
        e.setId(2L); e.setServerId(1L); e.setName("ep"); e.setRoute(mapOf("method", "POST", "path", "/a"));
        e.setResponseMode(ResponseModeEnum.SCENE);
        when(endpointRepository.findTop200ByServerIdOrderByIdDesc(1L)).thenReturn(Collections.singletonList(e));

        ListEndpointResponse views = service().listByServer(1L);

        assertThat(views.getItems().size()).isEqualTo(1);
        assertThat(views.getItems().get(0).getName()).isEqualTo("ep");
    }

    @Test
    void deleteRemovesScenesAndEndpoint() {
        EndpointEntity e = new EndpointEntity();
        e.setId(2L); e.setServerId(1L); e.setName("retired");
        ServerEntity server = httpServer();
        when(endpointRepository.findById(2L)).thenReturn(Optional.of(e));
        when(serverService.getWritableOrThrow(1L)).thenReturn(server);

        service().delete(2L);

        verify(sceneRepository).deleteByEndpointIdIn(java.util.List.of(2L));
        verify(endpointRepository).deleteById(2L);
        verify(serverManager).apply(server);
        verify(auditLogService).record(5L, AuditActionEnum.DELETE, AuditResourceTypeEnum.ENDPOINT, 2L, "retired");
    }
}
