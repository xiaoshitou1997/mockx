package io.mockx.service;

import org.springframework.data.domain.Sort;
import java.util.Optional;
import java.util.Collections;
import java.util.Arrays;
import io.mockx.entity.EndpointEntity;
import io.mockx.entity.UserEntity;
import io.mockx.common.web.Page;
import io.mockx.dto.server.ConnectionInfo;
import io.mockx.dto.server.CreateServerRequest;
import io.mockx.dto.server.EndpointExportView;
import io.mockx.dto.server.SceneExportView;
import io.mockx.dto.server.ServerConfig;
import io.mockx.dto.server.ServerExportView;
import io.mockx.dto.server.ServerView;
import io.mockx.dto.server.ServerHealthView;
import io.mockx.dto.server.UpdateServerRequest;
import io.mockx.entity.ServerEntity;
import io.mockx.entity.SceneEntity;
import io.mockx.enums.Protocol;
import io.mockx.enums.AuditAction;
import io.mockx.enums.AuditResourceType;
import io.mockx.enums.RuntimeServerStatus;
import io.mockx.enums.ServerEnvironment;
import io.mockx.enums.ResponseMode;
import io.mockx.enums.ServerStatus;
import io.mockx.common.error.ServiceException;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.repository.EndpointRepository;
import io.mockx.repository.SceneRepository;
import io.mockx.repository.ServerRepository;
import io.mockx.repository.UserRepository;
import io.mockx.security.UserPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ServerServiceTest {

    @Mock ServerRepository serverRepository;
    @Mock EndpointRepository endpointRepository;
    @Mock SceneRepository sceneRepository;
    @Mock UserRepository userRepository;
    @Mock ServerManager serverManager;
    @Mock WorkspaceService workspaceService;
    @Mock AuditLogService auditLogService;
    @Mock AiDataCleanupService aiDataCleanupService;

    private ServerService service() {
        return new ServerService(serverRepository, endpointRepository, sceneRepository, userRepository,
                serverManager, workspaceService, auditLogService,
                org.mockito.Mockito.mock(io.mockx.repository.AttachmentRepository.class),
                aiDataCleanupService);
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

    private ServerEntity server(long id, long userId, Long workspaceId, ServerStatus status) {
        ServerEntity s = new ServerEntity();
        s.setId(id); s.setUserId(userId); s.setWorkspaceId(workspaceId);
        s.setStatus(status); s.setProtocol(Protocol.HTTP); s.setHost("0.0.0.0"); s.setPort(8080);
        return s;
    }

    @Test
    void getOrThrowMissingThrowsNotFound() {
        when(serverRepository.findById(1L)).thenReturn(Optional.empty());
        ServiceException e = assertThrows(ServiceException.class, () -> service().getOrThrow(1L));
        assertEquals(MockxErrorCodeEnum.SERVER_NOT_FOUND, e.getErrorCode());
    }

    @Test
    void getOrThrowRejectsNonOwnerLegacyServer() {
        authenticate(9L, false);
        when(serverRepository.findById(1L)).thenReturn(Optional.of(server(1L, 1L, null, ServerStatus.STOPPED)));
        ServiceException e = assertThrows(ServiceException.class, () -> service().getOrThrow(1L));
        assertEquals(MockxErrorCodeEnum.SERVER_FORBIDDEN, e.getErrorCode());
    }

    @Test
    void getOrThrowAllowsOwnerLegacyServer() {
        authenticate(1L, false);
        when(serverRepository.findById(1L)).thenReturn(Optional.of(server(1L, 1L, null, ServerStatus.STOPPED)));
        assertEquals(1L, service().getOrThrow(1L).getId());
    }

    @Test
    void getOrThrowDelegatesToWorkspaceRequireRead() {
        authenticate(1L, false);
        when(serverRepository.findById(1L)).thenReturn(Optional.of(server(1L, 1L, 5L, ServerStatus.STOPPED)));
        service().getOrThrow(1L);
        verify(workspaceService).requireRead(5L);
    }

    @Test
    void getWritableOrThrowRejectsAdminForOthersServer() {
        // 2026-09-20 裁决：admin 纯管理角色——requireWrite 一律拒绝 admin
        authenticate(1L, true);
        when(serverRepository.findById(1L)).thenReturn(Optional.of(server(1L, 1L, 5L, ServerStatus.STOPPED)));
        org.mockito.Mockito.doThrow(new ServiceException(MockxErrorCodeEnum.SERVER_FORBIDDEN))
                .when(workspaceService).requireWrite(5L);
        ServiceException e = assertThrows(ServiceException.class, () -> service().getWritableOrThrow(1L));
        assertEquals(MockxErrorCodeEnum.SERVER_FORBIDDEN, e.getErrorCode());
    }

    @Test
    void createRejectsWhenWorkspaceNotWritable() {
        // 2026-09-20 裁决：admin 无业务写权限——建服务器在 requireWrite 处被拒
        authenticate(1L, true);
        org.mockito.Mockito.doThrow(new ServiceException(MockxErrorCodeEnum.SERVER_FORBIDDEN))
                .when(workspaceService).requireWrite(5L);
        ServiceException e = assertThrows(ServiceException.class,
                () -> service().create(5L, new CreateServerRequest("s", null, null, null, Protocol.HTTP, "h", 9000, false, null, null)));
        assertEquals(MockxErrorCodeEnum.SERVER_FORBIDDEN, e.getErrorCode());
    }

    @Test
    void createRejectsNullWorkspace() {
        authenticate(2L, false);
        ServiceException e = assertThrows(ServiceException.class,
                () -> service().create(null, new CreateServerRequest("s", null, null, null, Protocol.HTTP, "h", 9000, false, null, null)));
        assertEquals(MockxErrorCodeEnum.WORKSPACE_REQUIRED, e.getErrorCode());
    }

    @Test
    void createRejectsTlsWithoutCertificate() {
        authenticate(2L, false);
        ServiceException e = assertThrows(ServiceException.class,
                () -> service().create(5L, new CreateServerRequest("s", null, null, null, Protocol.HTTP, "h", 9000, true, null, null)));
        assertEquals(MockxErrorCodeEnum.TLS_REQUIRES_CERT, e.getErrorCode());
    }

    @Test
    void createRejectsDuplicateName() {
        authenticate(2L, false);
        when(serverRepository.countByUserIdAndName(5L, "s", null)).thenReturn(1L);
        ServiceException e = assertThrows(ServiceException.class,
                () -> service().create(5L, new CreateServerRequest("s", null, null, null, Protocol.HTTP, "h", 9000, false, null, null)));
        assertEquals(MockxErrorCodeEnum.SERVER_NAME_EXISTS, e.getErrorCode());
    }

    @Test
    void createRejectsPortInUse() {
        authenticate(2L, false);
        when(serverRepository.countByUserIdAndName(5L, "s", null)).thenReturn(0L);
        when(serverRepository.countByPort(9000, null)).thenReturn(1L);
        ServiceException e = assertThrows(ServiceException.class,
                () -> service().create(5L, new CreateServerRequest("s", null, null, null, Protocol.HTTP, "h", 9000, false, null, null)));
        assertEquals(MockxErrorCodeEnum.PORT_IN_USE, e.getErrorCode());
    }

    @Test
    void createNormalizesBlankHostAndSaves() {
        authenticate(2L, false);
        when(serverRepository.countByUserIdAndName(5L, "s", null)).thenReturn(0L);
        when(serverRepository.countByPort(9000, null)).thenReturn(0L);
        when(serverRepository.save(any())).thenAnswer(inv -> {
            ServerEntity s = inv.getArgument(0); s.setId(7L); return s;
        });

        ServerView view = service().create(5L, new CreateServerRequest("s", " demo ", null,
                Arrays.asList("api", " api "), Protocol.HTTP, "  ", 9000, false, null, null));

        assertEquals("0.0.0.0", view.getHost());
        assertEquals(Protocol.HTTP, view.getProtocol());
        assertEquals("demo", view.getDescription());
        assertEquals(Collections.singletonList("api"), view.getTags());
        verify(workspaceService).requireWrite(5L);
        verify(auditLogService).record(5L, AuditAction.CREATE, AuditResourceType.SERVER, 7L, "s");
    }

    @Test
    void updateTriggersRestartWhenPortChangesOnRunningServer() {
        authenticate(1L, false);
        ServerEntity s = server(1L, 1L, 5L, ServerStatus.RUNNING);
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
        ServerEntity s = server(1L, 1L, 5L, ServerStatus.RUNNING);
        s.setName("old");
        s.setTlsEnabled(false);
        when(serverRepository.findById(1L)).thenReturn(Optional.of(s));
        when(serverRepository.countByUserIdAndName(5L, "new", 1L)).thenReturn(0L);
        when(serverRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service().update(1L, new UpdateServerRequest("new", null, null, null, Protocol.HTTP, "0.0.0.0", 8080, false, null, null));

        verify(serverManager, never()).restart(any());
    }

    @Test
    void updateRejectsTlsEnabledWithoutCert() {
        authenticate(1L, false);
        ServerEntity s = server(1L, 1L, 5L, ServerStatus.STOPPED);
        when(serverRepository.findById(1L)).thenReturn(Optional.of(s));
        when(serverRepository.countByUserIdAndName(5L, "s2", 1L)).thenReturn(0L);

        ServiceException e = assertThrows(ServiceException.class,
                () -> service().update(1L, new UpdateServerRequest("s2", null, null, null, null, null, null, true, null, null)));
        assertEquals(MockxErrorCodeEnum.TLS_REQUIRES_CERT, e.getErrorCode());
    }

    @Test
    void startNoopsWhenAlreadyRunning() {
        authenticate(1L, false);
        ServerEntity s = server(1L, 1L, null, ServerStatus.RUNNING);
        when(serverRepository.findById(1L)).thenReturn(Optional.of(s));
        when(serverManager.isRunning(1L)).thenReturn(true);

        service().start(1L);

        verify(serverManager, never()).start(any());
    }

    @Test
    void startStartsWhenNotRunning() {
        authenticate(1L, false);
        ServerEntity s = server(1L, 1L, null, ServerStatus.STOPPED);
        when(serverRepository.findById(1L)).thenReturn(Optional.of(s));

        service().start(1L);

        verify(serverManager).start(s);
    }

    @Test
    void stopDelegatesToManager() {
        authenticate(1L, false);
        ServerEntity s = server(1L, 1L, null, ServerStatus.RUNNING);
        when(serverRepository.findById(1L)).thenReturn(Optional.of(s));
        service().stop(1L);
        verify(serverManager).stop(s);
    }

    @Test
    void restartDelegatesToManager() {
        authenticate(1L, false);
        ServerEntity s = server(1L, 1L, 5L, ServerStatus.RUNNING);
        when(serverRepository.findById(1L)).thenReturn(Optional.of(s));

        service().restart(1L);

        verify(serverManager).restart(s);
    }

    @Test
    void deleteStopsRunningServerAndCascades() {
        authenticate(1L, false);
        ServerEntity s = server(1L, 1L, null, ServerStatus.RUNNING);
        when(serverRepository.findById(1L)).thenReturn(Optional.of(s));
        EndpointEntity ep = new EndpointEntity();
        ep.setId(3L);
        when(endpointRepository.findByServerIdOrderByIdDesc(1L)).thenReturn(Collections.singletonList(ep));

        service().delete(1L);

        verify(serverManager).stop(s);
        verify(sceneRepository).deleteByEndpointId(3L);
        verify(endpointRepository).deleteByServerId(1L);
        verify(aiDataCleanupService).deleteByServerId(1L);
        verify(serverRepository).deleteById(1L);
        verify(serverManager).destroyCache(1L);
    }

    @Test
    void importRejectsRemovedMqttProtocol() {
        authenticate(1L, false);
        ServerConfig serverConfig = new ServerConfig(
                "mqtt-legacy", null, null, null, "MQTT", "0.0.0.0", 1883, false, null);
        ServerExportView config = new ServerExportView(serverConfig, Collections.emptyList());

        ServiceException e = assertThrows(ServiceException.class, () -> service().importConfig(5L, config));

        assertEquals(MockxErrorCodeEnum.PROTOCOL_NOT_SUPPORTED, e.getErrorCode());
        verify(serverRepository, never()).save(any(ServerEntity.class));
    }

    @Test
    void pageRejectsUnknownProtocolParam() {
        authenticate(1L, false);

        ServiceException e = assertThrows(ServiceException.class,
                () -> service().page(5L, 1, 10, "MQTT", null, null, null, null, null, null));

        assertEquals(MockxErrorCodeEnum.PROTOCOL_NOT_SUPPORTED, e.getErrorCode());
    }

    @Test
    void connectionInfoBuildsHttpExampleAndNormalizesHost() {
        authenticate(1L, false);
        ServerEntity s = server(1L, 1L, null, ServerStatus.RUNNING);
        s.setHost("0.0.0.0"); s.setPort(8080); s.setTlsEnabled(false);
        when(serverRepository.findById(1L)).thenReturn(Optional.of(s));

        ConnectionInfo info = service().connectionInfo(1L);

        assertEquals("http://127.0.0.1:8080/", info.getExample());
        assertEquals("127.0.0.1", info.getHost());
    }

    @Test
    void connectionInfoBuildsTlsAndOtherProtocolExamples() {
        authenticate(1L, false);
        when(serverRepository.findById(eq(1L))).thenReturn(Optional.of(server(1L, 1L, null, ServerStatus.RUNNING)));
        ServerService svc = service();

        ServerEntity https = server(1L, 1L, null, ServerStatus.RUNNING); https.setProtocol(Protocol.HTTP); https.setTlsEnabled(true);
        when(serverRepository.findById(1L)).thenReturn(Optional.of(https));
        assertTrue(svc.connectionInfo(1L).getExample().startsWith("https://"));

        ServerEntity snmp = server(1L, 1L, null, ServerStatus.RUNNING); snmp.setProtocol(Protocol.SNMP);
        when(serverRepository.findById(1L)).thenReturn(Optional.of(snmp));
        assertTrue(svc.connectionInfo(1L).getExample().startsWith("snmpget"));

        ServerEntity coap = server(1L, 1L, null, ServerStatus.RUNNING); coap.setProtocol(Protocol.COAP);
        when(serverRepository.findById(1L)).thenReturn(Optional.of(coap));
        assertTrue(svc.connectionInfo(1L).getExample().startsWith("coap://"));

        ServerEntity ws = server(1L, 1L, null, ServerStatus.RUNNING); ws.setProtocol(Protocol.WEBSOCKET);
        when(serverRepository.findById(1L)).thenReturn(Optional.of(ws));
        assertTrue(svc.connectionInfo(1L).getExample().startsWith("ws://"));

    }

    @Test
    void healthReportsRuntimeMismatchCountsAndRestartRequirementWithoutProbing() {
        authenticate(1L, false);
        ServerEntity s = server(1L, 1L, 5L, ServerStatus.RUNNING);
        s.setEnvironment(ServerEnvironment.TEST);
        s.setRestartRequired(true);
        when(serverRepository.findById(1L)).thenReturn(Optional.of(s));
        when(serverManager.isRunning(1L)).thenReturn(false);
        when(endpointRepository.countByServerId(1L)).thenReturn(2L);
        when(sceneRepository.countByServerId(1L)).thenReturn(3L);

        ServerHealthView health = service().health(1L);

        assertEquals(ServerStatus.RUNNING, health.getConfiguredStatus());
        assertEquals(RuntimeServerStatus.STOPPED, health.getRuntimeStatus());
        assertFalse(health.isConsistent());
        assertEquals(2L, health.getEndpointCount());
        assertEquals(3L, health.getSceneCount());
        assertTrue(health.isRestartRequired());
        assertEquals(2, health.getDiagnostics().size());
    }

    @Test
    void markRestartRequiredOnlyForRunningCoapServer() {
        ServerEntity s = server(1L, 1L, 5L, ServerStatus.RUNNING);
        s.setProtocol(Protocol.COAP);

        service().markRestartRequired(s);

        assertTrue(s.getRestartRequired());
        verify(serverRepository).updateRestartRequired(1L, true);
    }

    @Test
    void pageRejectsNonAdminWithoutWorkspace() {
        authenticate(2L, false);
        ServiceException e = assertThrows(ServiceException.class,
                () -> service().page(null, 1, 10, null, null, null, null, null, "createdAt", "desc"));
        assertEquals(MockxErrorCodeEnum.WORKSPACE_REQUIRED, e.getErrorCode());
    }

    @Test
    void pageReturnsViewsForAdminWithoutWorkspace() {
        authenticate(1L, true);
        ServerEntity s = server(1L, 2L, null, ServerStatus.RUNNING);
        Pageable pageable = PageRequest.of(0, 10, JpaSort.unsafe(Sort.Direction.DESC, "s.\"created_at\"")
                .and(JpaSort.unsafe(Sort.Direction.ASC, "s.\"id\"")));
        when(serverRepository.findPage(null, null, null, null, null, null, pageable))
                .thenReturn(new PageImpl<>(Collections.singletonList(s), pageable, 1));
        UserEntity u = new UserEntity(); u.setId(2L); u.setName("alice");
        when(userRepository.findByIdIn(Collections.singletonList(2L))).thenReturn(Collections.singletonList(u));

        Page<ServerView> result = service().page(null, 1, 10, null, null, null, null, null, "createdAt", "desc");

        assertEquals(1, result.getRows().size());
        assertEquals("alice", result.getRows().get(0).getUserName());
    }

    @Test
    void clonePreservesEndpointAndScenePriority() {
        authenticate(2L, false);
        ServerEntity source = server(1L, 2L, 5L, ServerStatus.RUNNING);
        source.setName("source");
        when(serverRepository.findById(1L)).thenReturn(Optional.of(source));
        when(serverRepository.countByPort(8080, null)).thenReturn(1L);
        when(serverRepository.countByPort(8081, null)).thenReturn(0L);
        when(serverRepository.save(any())).thenAnswer(invocation -> {
            ServerEntity saved = invocation.getArgument(0);
            saved.setId(2L);
            return saved;
        });
        EndpointEntity endpoint = new EndpointEntity();
        endpoint.setId(10L);
        endpoint.setName("GET demo");
        endpoint.setResponseMode(ResponseMode.SCENE);
        when(endpointRepository.findByServerIdOrderByIdDesc(1L)).thenReturn(Collections.singletonList(endpoint));
        when(endpointRepository.save(any())).thenAnswer(invocation -> {
            EndpointEntity saved = invocation.getArgument(0);
            saved.setId(11L);
            return saved;
        });
        SceneEntity scene = new SceneEntity();
        scene.setName("high priority");
        scene.setPriority(80);
        when(sceneRepository.findByEndpointIdOrderByIdAsc(10L)).thenReturn(Collections.singletonList(scene));

        ServerView clone = service().clone(1L, null);

        assertEquals(8081, clone.getPort());
        verify(sceneRepository).save(org.mockito.ArgumentMatchers.argThat(saved ->
                saved.getEndpointId().equals(11L) && saved.getPriority().equals(80)));
    }

    @Test
    void exportAndImportPreserveScenePriority() {
        authenticate(2L, false);
        ServerEntity source = server(1L, 2L, 5L, ServerStatus.STOPPED);
        source.setName("portable");
        when(serverRepository.findById(1L)).thenReturn(Optional.of(source));
        EndpointEntity endpoint = new EndpointEntity();
        endpoint.setId(10L);
        endpoint.setName("endpoint");
        endpoint.setRoute(new HashMap<>());
        endpoint.setResponseMode(ResponseMode.SCENE);
        SceneEntity scene = new SceneEntity();
        scene.setName("fallback");
        scene.setPriority(-10);
        scene.setCondition(new HashMap<>());
        scene.setResponsePayload(new HashMap<>());
        when(endpointRepository.findByServerIdOrderByIdDesc(1L)).thenReturn(Collections.singletonList(endpoint));
        when(sceneRepository.findByEndpointIdOrderByIdAsc(10L)).thenReturn(Collections.singletonList(scene));

        ServerExportView exported = service().exportConfig(1L);
        assertEquals(-10, exported.getEndpoints().get(0).getScenes().get(0).getPriority());

        ServerConfig config = new ServerConfig("imported", null, null, null,
                Protocol.HTTP.name(), "0.0.0.0", 8080, false, null);
        SceneExportView importedScene = new SceneExportView("fallback", 45, new HashMap<>(), new HashMap<>());
        EndpointExportView importedEndpoint = new EndpointExportView("endpoint", new HashMap<>(), null, null,
                ResponseMode.SCENE.name(), null, null, Collections.singletonList(importedScene));
        when(serverRepository.countByPort(8080, null)).thenReturn(0L);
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

        service().importConfig(5L, new ServerExportView(config, Collections.singletonList(importedEndpoint)));

        verify(sceneRepository).save(org.mockito.ArgumentMatchers.argThat(saved -> saved.getPriority().equals(45)));
    }
}
