package io.mockx.service.service;
import io.mockx.service.response.server.CloneServerResponse;
import io.mockx.service.response.server.CreateServerResponse;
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
import io.mockx.service.entity.UserEntity;
import io.mockx.common.web.Page;
import io.mockx.service.response.server.GetServerConnectionResponse;
import io.mockx.service.request.server.CreateServerRequest;
import io.mockx.service.response.server.EndpointExportResponse;
import io.mockx.service.response.server.SceneExportResponse;
import io.mockx.service.response.server.ExportedServerConfig;
import io.mockx.service.response.server.ExportServerResponse;
import io.mockx.service.response.server.PageServerResponseItem;
import io.mockx.service.response.server.GetServerHealthResponse;
import io.mockx.service.request.server.UpdateServerRequest;
import io.mockx.service.entity.ServerEntity;
import io.mockx.service.entity.SceneEntity;
import io.mockx.service.enums.ProtocolEnum;
import io.mockx.service.enums.AuditActionEnum;
import io.mockx.service.enums.AuditResourceTypeEnum;
import io.mockx.service.enums.RuntimeServerStatusEnum;
import io.mockx.service.enums.ServerEnvironmentEnum;
import io.mockx.service.enums.ResponseModeEnum;
import io.mockx.service.enums.ServerStatusEnum;
import io.mockx.common.error.ServiceException;
import io.mockx.service.repository.EndpointRepository;
import io.mockx.service.repository.SceneRepository;
import io.mockx.service.repository.ServerRepository;
import io.mockx.service.repository.UserRepository;
import io.mockx.service.security.UserPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.JpaSort;
import org.springframework.data.domain.Pageable;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Set;
import java.util.List;
import java.util.HashMap;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import io.mockx.service.exception.ServerErrorCodeEnum;
import io.mockx.service.exception.WorkspaceErrorCodeEnum;
import io.mockx.service.repository.AttachmentRepository;
import io.mockx.service.service.ConversationService;
import io.mockx.service.service.AuditLogService;
import io.mockx.service.service.ServerManager;
import io.mockx.service.service.ServerPageQuery;
import io.mockx.service.service.ServerService;
import io.mockx.service.service.WorkspaceService;

@ExtendWith(MockitoExtension.class)
class ServerServiceTest {
    @BeforeAll
    static void initMappers() {
        JsonMapper mapper = JsonMapper.builder()
                .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
                .build();
        JsonUtils.setMapperForTesting(mapper);
        MatchUtils.setMapperForTesting(mapper);
    }

    @Mock ServerRepository serverRepository;
    @Mock EndpointRepository endpointRepository;
    @Mock SceneRepository sceneRepository;
    @Mock UserRepository userRepository;
    @Mock ServerManager serverManager;
    @Mock WorkspaceService workspaceService;
    @Mock AuditLogService auditLogService;
    @Mock AttachmentService attachmentService;
    @Mock ConversationService conversationService;

    private ServerService service() {
        return new ServerService(serverRepository, endpointRepository, sceneRepository, userRepository,
                serverManager, workspaceService, auditLogService,
                attachmentService, conversationService);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private void authenticate(long userId, boolean admin) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        new UserPrincipal(userId, "u" + userId, admin ? "ADMIN" : "USER"),
                        null, Collections.emptyList()));
    }

    private ServerEntity server(long id, long userId, Long workspaceId, ServerStatusEnum status) {
        ServerEntity s = new ServerEntity();
        s.setId(id); s.setUserId(userId); s.setWorkspaceId(workspaceId);
        s.setStatus(status); s.setProtocol(ProtocolEnum.HTTP); s.setHost("0.0.0.0"); s.setPort(8080);
        return s;
    }

    @Test
    void getOrThrowMissingThrowsNotFound() {
        when(serverRepository.findById(1L)).thenReturn(Optional.empty());
        ServiceException e = catchThrowableOfType(() -> service().getOrThrow(1L), ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(ServerErrorCodeEnum.SERVER_NOT_FOUND);
    }

    @Test
    void getOrThrowRejectsNonOwnerLegacyServer() {
        authenticate(9L, false);
        when(serverRepository.findById(1L)).thenReturn(Optional.of(server(1L, 1L, null, ServerStatusEnum.STOPPED)));
        ServiceException e = catchThrowableOfType(() -> service().getOrThrow(1L), ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(ServerErrorCodeEnum.SERVER_FORBIDDEN);
    }

    @Test
    void getOrThrowAllowsOwnerLegacyServer() {
        authenticate(1L, false);
        when(serverRepository.findById(1L)).thenReturn(Optional.of(server(1L, 1L, null, ServerStatusEnum.STOPPED)));
        assertThat(service().getOrThrow(1L).getId()).isEqualTo(1L);
    }

    @Test
    void getOrThrowDelegatesToWorkspaceRequireRead() {
        authenticate(1L, false);
        when(serverRepository.findById(1L)).thenReturn(Optional.of(server(1L, 1L, 5L, ServerStatusEnum.STOPPED)));
        service().getOrThrow(1L);
        verify(workspaceService).requireRead(5L);
    }

    @Test
    void getWritableOrThrowRejectsAdminForOthersServer() {
        authenticate(1L, true);
        when(serverRepository.findById(1L)).thenReturn(Optional.of(server(1L, 1L, 5L, ServerStatusEnum.STOPPED)));
        org.mockito.Mockito.doThrow(new ServiceException(ServerErrorCodeEnum.SERVER_FORBIDDEN))
                .when(workspaceService).requireWrite(5L);
        ServiceException e = catchThrowableOfType(() -> service().getWritableOrThrow(1L), ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(ServerErrorCodeEnum.SERVER_FORBIDDEN);
    }

    @Test
    void createRejectsWhenWorkspaceNotWritable() {
        authenticate(1L, true);
        org.mockito.Mockito.doThrow(new ServiceException(ServerErrorCodeEnum.SERVER_FORBIDDEN))
                .when(workspaceService).requireWrite(5L);
        ServiceException e = catchThrowableOfType(() -> service().create(5L, new CreateServerRequest("s", null, null, null, ProtocolEnum.HTTP, "h", 9000, false, null, null)), ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(ServerErrorCodeEnum.SERVER_FORBIDDEN);
    }

    @Test
    void createRejectsNullWorkspace() {
        authenticate(2L, false);
        ServiceException e = catchThrowableOfType(() -> service().create(null, new CreateServerRequest("s", null, null, null, ProtocolEnum.HTTP, "h", 9000, false, null, null)), ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(WorkspaceErrorCodeEnum.WORKSPACE_REQUIRED);
    }

    @Test
    void createRejectsTlsWithoutCertificate() {
        authenticate(2L, false);
        ServiceException e = catchThrowableOfType(() -> service().create(5L, new CreateServerRequest("s", null, null, null, ProtocolEnum.HTTP, "h", 9000, true, null, null)), ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(ServerErrorCodeEnum.TLS_REQUIRES_CERT);
    }

    @Test
    void createRejectsDuplicateName() {
        authenticate(2L, false);
        when(serverRepository.countByUserIdAndName(5L, "s", null)).thenReturn(1L);
        ServiceException e = catchThrowableOfType(() -> service().create(5L, new CreateServerRequest("s", null, null, null, ProtocolEnum.HTTP, "h", 9000, false, null, null)), ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(ServerErrorCodeEnum.SERVER_NAME_EXISTS);
    }

    @Test
    void createRejectsPortInUse() {
        authenticate(2L, false);
        when(serverRepository.countByUserIdAndName(5L, "s", null)).thenReturn(0L);
        when(serverRepository.countByPort(9000, null)).thenReturn(1L);
        ServiceException e = catchThrowableOfType(() -> service().create(5L, new CreateServerRequest("s", null, null, null, ProtocolEnum.HTTP, "h", 9000, false, null, null)), ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(ServerErrorCodeEnum.PORT_IN_USE);
    }

    @Test
    void createNormalizesBlankHostAndSaves() {
        authenticate(2L, false);
        when(serverRepository.countByUserIdAndName(5L, "s", null)).thenReturn(0L);
        when(serverRepository.countByPort(9000, null)).thenReturn(0L);
        when(serverRepository.save(any())).thenAnswer(inv -> {
            ServerEntity s = inv.getArgument(0); s.setId(7L); return s;
        });

        CreateServerResponse view = service().create(5L, new CreateServerRequest("s", " demo ", null,
                Arrays.asList("api", " api "), ProtocolEnum.HTTP, "  ", 9000, false, null, null));

        assertThat(view.getId()).isEqualTo(7L);
        org.mockito.ArgumentCaptor<ServerEntity> saved = org.mockito.ArgumentCaptor.forClass(ServerEntity.class);
        verify(serverRepository).save(saved.capture());
        assertThat(saved.getValue().getHost()).isEqualTo("0.0.0.0");
        assertThat(saved.getValue().getProtocol()).isEqualTo(ProtocolEnum.HTTP);
        assertThat(saved.getValue().getDescription()).isEqualTo("demo");
        assertThat(saved.getValue().getTags()).isEqualTo(Collections.singletonList("api"));
        verify(workspaceService).requireWrite(5L);
        verify(auditLogService).record(5L, AuditActionEnum.CREATE, AuditResourceTypeEnum.SERVER, 7L, "s");
    }

    @Test
    void updateTriggersRestartWhenPortChangesOnRunningServer() {
        authenticate(1L, false);
        ServerEntity s = server(1L, 1L, 5L, ServerStatusEnum.RUNNING);
        when(serverRepository.findById(1L)).thenReturn(Optional.of(s));
        when(serverRepository.countByPort(9001, 1L)).thenReturn(0L);
        when(serverRepository.countByUserIdAndName(5L, "s2", 1L)).thenReturn(0L);
        when(serverRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service().update(1L, new UpdateServerRequest("s2", null, null, null, null, null, 9001, null, null, null));

        verify(serverManager).restart(s);
    }

    @Test
    void updateDoesNotRestartWhenConnectionSettingsAreUnchanged() {
        authenticate(1L, false);
        ServerEntity s = server(1L, 1L, 5L, ServerStatusEnum.RUNNING);
        s.setName("old");
        s.setTlsEnabled(false);
        when(serverRepository.findById(1L)).thenReturn(Optional.of(s));
        when(serverRepository.countByUserIdAndName(5L, "new", 1L)).thenReturn(0L);
        when(serverRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service().update(1L, new UpdateServerRequest("new", null, null, null, ProtocolEnum.HTTP, "0.0.0.0", 8080, false, null, null));

        verify(serverManager, never()).restart(any());
    }

    @Test
    void updateRejectsTlsEnabledWithoutCert() {
        authenticate(1L, false);
        ServerEntity s = server(1L, 1L, 5L, ServerStatusEnum.STOPPED);
        when(serverRepository.findById(1L)).thenReturn(Optional.of(s));
        when(serverRepository.countByUserIdAndName(5L, "s2", 1L)).thenReturn(0L);

        ServiceException e = catchThrowableOfType(() -> service().update(1L, new UpdateServerRequest("s2", null, null, null, null, null, null, true, null, null)), ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(ServerErrorCodeEnum.TLS_REQUIRES_CERT);
    }

    @Test
    void startNoopsWhenAlreadyRunning() {
        authenticate(1L, false);
        ServerEntity s = server(1L, 1L, null, ServerStatusEnum.RUNNING);
        when(serverRepository.findById(1L)).thenReturn(Optional.of(s));
        when(serverManager.isRunning(1L)).thenReturn(true);

        service().start(1L);

        verify(serverManager, never()).start(any());
    }

    @Test
    void startStartsWhenNotRunning() {
        authenticate(1L, false);
        ServerEntity s = server(1L, 1L, null, ServerStatusEnum.STOPPED);
        when(serverRepository.findById(1L)).thenReturn(Optional.of(s));

        service().start(1L);

        verify(serverManager).start(s);
    }

    @Test
    void stopDelegatesToManager() {
        authenticate(1L, false);
        ServerEntity s = server(1L, 1L, null, ServerStatusEnum.RUNNING);
        when(serverRepository.findById(1L)).thenReturn(Optional.of(s));
        service().stop(1L);
        verify(serverManager).stop(s);
    }

    @Test
    void restartDelegatesToManager() {
        authenticate(1L, false);
        ServerEntity s = server(1L, 1L, 5L, ServerStatusEnum.RUNNING);
        when(serverRepository.findById(1L)).thenReturn(Optional.of(s));

        service().restart(1L);

        verify(serverManager).restart(s);
    }

    @Test
    void deleteStopsRunningServerAndCascades() {
        authenticate(1L, false);
        ServerEntity s = server(1L, 1L, null, ServerStatusEnum.RUNNING);
        when(serverRepository.findById(1L)).thenReturn(Optional.of(s));
        EndpointEntity ep = new EndpointEntity();
        ep.setId(3L);
        when(endpointRepository.findByServerIdOrderByIdDesc(1L)).thenReturn(Collections.singletonList(ep));

        service().delete(1L);

        verify(serverManager).stop(s);
        verify(sceneRepository).deleteByEndpointIdIn(java.util.List.of(3L));
        verify(endpointRepository).deleteByServerId(1L);
        verify(conversationService).deleteByServer(1L);
        verify(attachmentService).deleteServerAttachments(1L);
        verify(serverRepository).deleteById(1L);
        verify(serverManager).destroyCache(1L);
    }

    @Test
    void importRejectsRemovedMqttProtocol() {
        authenticate(1L, false);
        ExportedServerConfig serverConfig = new ExportedServerConfig(
                "mqtt-legacy", null, null, null, "MQTT", "0.0.0.0", 1883, false, null);
        ExportServerResponse config = new ExportServerResponse(serverConfig, Collections.emptyList());

        ServiceException e = catchThrowableOfType(() -> service().importConfig(5L, config), ServiceException.class);
        assertThat(e).isNotNull();

        assertThat(e.getErrorCode()).isEqualTo(ServerErrorCodeEnum.PROTOCOL_NOT_SUPPORTED);
        verify(serverRepository, never()).save(any(ServerEntity.class));
    }

    @Test
    void connectionInfoBuildsHttpExampleAndNormalizesHost() {
        authenticate(1L, false);
        ServerEntity s = server(1L, 1L, null, ServerStatusEnum.RUNNING);
        s.setHost("0.0.0.0"); s.setPort(8080); s.setTlsEnabled(false);
        when(serverRepository.findById(1L)).thenReturn(Optional.of(s));

        GetServerConnectionResponse info = service().getConnectionInfo(1L);

        assertThat(info.getExample()).isEqualTo("http://127.0.0.1:8080/");
        assertThat(info.getHost()).isEqualTo("127.0.0.1");
    }

    @Test
    void connectionInfoBuildsTlsAndOtherProtocolExamples() {
        authenticate(1L, false);
        when(serverRepository.findById(eq(1L))).thenReturn(Optional.of(server(1L, 1L, null, ServerStatusEnum.RUNNING)));
        ServerService svc = service();

        ServerEntity https = server(1L, 1L, null, ServerStatusEnum.RUNNING); https.setProtocol(ProtocolEnum.HTTP); https.setTlsEnabled(true);
        when(serverRepository.findById(1L)).thenReturn(Optional.of(https));
        assertThat(svc.getConnectionInfo(1L).getExample().startsWith("https://")).isTrue();

        ServerEntity snmp = server(1L, 1L, null, ServerStatusEnum.RUNNING); snmp.setProtocol(ProtocolEnum.SNMP);
        when(serverRepository.findById(1L)).thenReturn(Optional.of(snmp));
        assertThat(svc.getConnectionInfo(1L).getExample().startsWith("snmpget")).isTrue();

        ServerEntity coap = server(1L, 1L, null, ServerStatusEnum.RUNNING); coap.setProtocol(ProtocolEnum.COAP);
        when(serverRepository.findById(1L)).thenReturn(Optional.of(coap));
        assertThat(svc.getConnectionInfo(1L).getExample().startsWith("coap://")).isTrue();

        ServerEntity ws = server(1L, 1L, null, ServerStatusEnum.RUNNING); ws.setProtocol(ProtocolEnum.WEBSOCKET);
        when(serverRepository.findById(1L)).thenReturn(Optional.of(ws));
        assertThat(svc.getConnectionInfo(1L).getExample().startsWith("ws://")).isTrue();

    }

    @Test
    void healthReportsRuntimeMismatchCountsAndRestartRequirementWithoutProbing() {
        authenticate(1L, false);
        ServerEntity s = server(1L, 1L, 5L, ServerStatusEnum.RUNNING);
        s.setEnvironment(ServerEnvironmentEnum.TEST);
        s.setRestartRequired(true);
        when(serverRepository.findById(1L)).thenReturn(Optional.of(s));
        when(serverManager.isRunning(1L)).thenReturn(false);
        when(endpointRepository.countByServerId(1L)).thenReturn(2L);
        when(sceneRepository.countByServerId(1L)).thenReturn(3L);

        GetServerHealthResponse health = service().getHealth(1L);

        assertThat(health.getConfiguredStatus()).isEqualTo(ServerStatusEnum.RUNNING);
        assertThat(health.getRuntimeStatus()).isEqualTo(RuntimeServerStatusEnum.STOPPED);
        assertThat(health.isConsistent()).isFalse();
        assertThat(health.getEndpointCount()).isEqualTo(2L);
        assertThat(health.getSceneCount()).isEqualTo(3L);
        assertThat(health.isRestartRequired()).isTrue();
        assertThat(health.getDiagnostics().size()).isEqualTo(2);
    }

    @Test
    void markRestartRequiredOnlyForRunningCoapServer() {
        ServerEntity s = server(1L, 1L, 5L, ServerStatusEnum.RUNNING);
        s.setProtocol(ProtocolEnum.COAP);

        service().markRestartRequired(s);

        assertThat(s.getRestartRequired()).isTrue();
        verify(serverRepository).updateRestartRequired(1L, true);
    }

    @Test
    void pageRejectsNonAdminWithoutWorkspace() {
        authenticate(2L, false);
        ServiceException e = catchThrowableOfType(() -> service().page(new ServerPageQuery(null, 1, 10, null, null, null, null, null, "createdAt", "desc")), ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(WorkspaceErrorCodeEnum.WORKSPACE_REQUIRED);
    }

    @Test
    void pageReturnsViewsForAdminWithoutWorkspace() {
        authenticate(1L, true);
        ServerEntity s = server(1L, 2L, null, ServerStatusEnum.RUNNING);
        Pageable pageable = PageRequest.of(0, 10, JpaSort.unsafe(Sort.Direction.DESC, "s.\"created_at\"")
                .and(JpaSort.unsafe(Sort.Direction.ASC, "s.\"id\"")));
        when(serverRepository.findPage(null, null, null, null, null, null, pageable))
                .thenReturn(new PageImpl<>(Collections.singletonList(s), pageable, 1));
        UserEntity u = new UserEntity(); u.setId(2L); u.setName("alice");
        when(userRepository.findByIdIn(Collections.singletonList(2L))).thenReturn(Collections.singletonList(u));

        Page<PageServerResponseItem> result = service().page(new ServerPageQuery(null, 1, 10, null, null, null, null, null, "createdAt", "desc"));

        assertThat(result.items().size()).isEqualTo(1);
        assertThat(result.items().get(0).getUserName()).isEqualTo("alice");
    }

    @Test
    void clonePreservesEndpointAndScenePriority() {
        authenticate(2L, false);
        ServerEntity source = server(1L, 2L, 5L, ServerStatusEnum.RUNNING);
        source.setName("source");
        when(serverRepository.findById(1L)).thenReturn(Optional.of(source));
        when(serverRepository.findOccupiedPortsInRange(8080, 8180)).thenReturn(java.util.Set.of(8080));
        when(serverRepository.save(any())).thenAnswer(invocation -> {
            ServerEntity saved = invocation.getArgument(0);
            saved.setId(2L);
            return saved;
        });
        EndpointEntity endpoint = new EndpointEntity();
        endpoint.setId(10L);
        endpoint.setName("GET demo");
        endpoint.setResponseMode(ResponseModeEnum.SCENE);
        when(endpointRepository.findByServerIdOrderByIdDesc(1L)).thenReturn(Collections.singletonList(endpoint));
        when(endpointRepository.save(any())).thenAnswer(invocation -> {
            EndpointEntity saved = invocation.getArgument(0);
            saved.setId(11L);
            return saved;
        });
        SceneEntity scene = new SceneEntity();
        scene.setEndpointId(10L);
        scene.setName("high priority");
        scene.setPriority(80);
        when(sceneRepository.findByEndpointIdInOrderByIdAsc(Collections.singletonList(10L)))
                .thenReturn(Collections.singletonList(scene));

        CloneServerResponse clone = service().clone(1L, null);

        assertThat(clone.getId()).isNotNull();
        org.mockito.ArgumentCaptor<ServerEntity> serverCaptor = org.mockito.ArgumentCaptor.forClass(ServerEntity.class);
        verify(serverRepository, org.mockito.Mockito.atLeastOnce()).save(serverCaptor.capture());
        assertThat(serverCaptor.getAllValues()).anyMatch(s -> s.getPort() != null && s.getPort() == 8081);
        ArgumentCaptor<SceneEntity> sceneCaptor = ArgumentCaptor.forClass(SceneEntity.class);
        verify(sceneRepository, org.mockito.Mockito.atLeastOnce()).save(sceneCaptor.capture());
        assertThat(sceneCaptor.getAllValues())
                .anyMatch(saved -> saved.getEndpointId() != null
                        && saved.getEndpointId().equals(11L)
                        && saved.getPriority() != null
                        && saved.getPriority() == 80);
    }

    @Test
    void exportAndImportPreserveScenePriority() {
        authenticate(2L, false);
        ServerEntity source = server(1L, 2L, 5L, ServerStatusEnum.STOPPED);
        source.setName("portable");
        when(serverRepository.findById(1L)).thenReturn(Optional.of(source));
        EndpointEntity endpoint = new EndpointEntity();
        endpoint.setId(10L);
        endpoint.setName("endpoint");
        endpoint.setRoute(new HashMap<>());
        endpoint.setResponseMode(ResponseModeEnum.SCENE);
        SceneEntity scene = new SceneEntity();
        scene.setEndpointId(10L);
        scene.setName("fallback");
        scene.setPriority(-10);
        scene.setCondition(new HashMap<>());
        scene.setResponsePayload(new HashMap<>());
        when(endpointRepository.findByServerIdOrderByIdDesc(1L)).thenReturn(Collections.singletonList(endpoint));
        when(sceneRepository.findByEndpointIdInOrderByIdAsc(Collections.singletonList(10L)))
                .thenReturn(Collections.singletonList(scene));

        ExportServerResponse exported = service().exportConfig(1L);
        assertThat(exported.getEndpoints().get(0).getScenes().get(0).getPriority()).isEqualTo(-10);

        ExportedServerConfig config = new ExportedServerConfig("imported", null, null, null,
                ProtocolEnum.HTTP.name(), "0.0.0.0", 8080, false, null);
        SceneExportResponse importedScene = new SceneExportResponse("fallback", 45, new HashMap<>(), new HashMap<>());
        EndpointExportResponse importedEndpoint = new EndpointExportResponse("endpoint", new HashMap<>(), null, null,
                ResponseModeEnum.SCENE.name(), null, null, Collections.singletonList(importedScene));
        when(serverRepository.findOccupiedPortsInRange(8080, 8180)).thenReturn(java.util.Set.of());
        when(serverRepository.save(any())).thenAnswer(invocation -> {
            ServerEntity saved = invocation.getArgument(0);
            saved.setId(3L);
            return saved;
        });
        when(endpointRepository.save(any())).thenAnswer(invocation -> {
            EndpointEntity saved = invocation.getArgument(0);
            saved.setId(12L);
            return saved;
        });

        service().importConfig(5L, new ExportServerResponse(config, Collections.singletonList(importedEndpoint)));

        verify(sceneRepository).save(org.mockito.ArgumentMatchers.argThat(saved -> saved.getPriority().equals(45)));
    }
}
