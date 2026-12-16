package io.mockx.service.service;

import tools.jackson.databind.json.JsonMapper;
import org.springframework.data.domain.Sort;
import java.util.Optional;
import java.util.Collections;
import java.util.Arrays;
import io.mockx.service.response.cache.CacheSnapshotEntry;
import io.mockx.service.service.protocol.store.ServerStoreRegistry;
import io.mockx.service.service.protocol.cache.ServerCacheRegistry;
import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.response.server.GetServerManagementResp;
import io.mockx.service.entity.enums.ServerStatusEnum;
import io.mockx.service.entity.enums.ProtocolEnum;
import io.mockx.service.entity.ServerEntity;
import io.mockx.common.error.ServiceException;
import io.mockx.service.service.protocol.ProtocolServer;
import io.mockx.service.repository.ServerRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Set;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.mockito.Mockito.when;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import io.mockx.service.exception.ServerErrorCodeEnum;
import io.mockx.service.service.protocol.cache.ServerCacheRegistry;
import io.mockx.service.service.ManagementService;
import io.mockx.service.service.RequestLogService;
import io.mockx.service.service.ServerManager;
import io.mockx.service.service.protocol.store.ServerStoreRegistry;

@ExtendWith(MockitoExtension.class)
class ManagementServiceTest {

    @Mock ServerRepository serverRepository;
    @Mock ServerCacheRegistry serverCacheRegistry;
    @Mock ServerStoreRegistry serverStoreRegistry;
    @Mock RequestLogService requestLogService;
    @Mock ServerManager serverManager;
    @Mock ProtocolServer protocolServer;

    private final JsonMapper objectMapper = JsonMapper.builder().build();

    private ManagementService service() {
        return new ManagementService(serverRepository, serverCacheRegistry, serverStoreRegistry,
                requestLogService, null, serverManager, null, objectMapper);
    }

    private ServerEntity server(String panelsJson) {
        ServerEntity s = new ServerEntity();
        s.setId(5L); s.setName("svc"); s.setProtocol(ProtocolEnum.HTTP); s.setHost("127.0.0.1"); s.setPort(8080);
        s.setStatus(ServerStatusEnum.RUNNING); s.setSourceTemplateId(2L); s.setPanelsJson(panelsJson);
        return s;
    }

    @Test
    void overviewThrowsWhenServerMissing() {
        when(serverRepository.findById(9L)).thenReturn(Optional.empty());
        ServiceException e = catchThrowableOfType(() -> service().getOverview(9L, 10), ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(ServerErrorCodeEnum.SERVER_NOT_FOUND);
    }

    @Test
    void overviewAggregatesCacheStoreAndPanels() {
        ServerEntity s = server("[{\"title\":\"inbox\"}]");
        when(serverRepository.findById(5L)).thenReturn(Optional.of(s));
        when(serverCacheRegistry.snapshot(5L)).thenReturn(Collections.singletonList(new CacheSnapshotEntry("k", "v", 100L)));
        when(serverStoreRegistry.snapshotAll(5L, 100)).thenReturn(Collections.singletonMap("logs", Collections.emptyList()));

        GetServerManagementResp result = service().getOverview(5L, 10);

        assertThat(result.getServer().getName()).isEqualTo("svc");
        assertThat(((List<?>) result.getPanels()).size()).isEqualTo(1);
    }

    @Test
    void overviewWithNullPanelsJsonYieldsEmptyPanels() {
        when(serverRepository.findById(5L)).thenReturn(Optional.of(server(null)));
        when(serverCacheRegistry.snapshot(5L)).thenReturn(Collections.emptyList());
        when(serverStoreRegistry.snapshotAll(5L, 100)).thenReturn(Collections.emptyMap());

        GetServerManagementResp result = service().getOverview(5L, 10);

        assertThat(result.getPanels()).isEqualTo(Collections.emptyList());
    }

    @Test
    void overviewWithInvalidPanelsJsonIsRejected() {
        when(serverRepository.findById(5L)).thenReturn(Optional.of(server("not-json{")));

        io.mockx.common.error.ServiceException exception =
                org.assertj.core.api.Assertions.catchThrowableOfType(() -> service().getOverview(5L, 10),
                        io.mockx.common.error.ServiceException.class);

        assertThat(exception).isNotNull();
        assertThat(exception.getErrorCode()).isEqualTo(ServerErrorCodeEnum.MANAGEMENT_PANELS_INVALID);
    }

    @Test
    void overviewInjectsDefaultSessionsPanelWhenNoPanelsButSessionsExist() {
        when(serverRepository.findById(5L)).thenReturn(Optional.of(server(null)));
        when(serverCacheRegistry.snapshot(5L)).thenReturn(Collections.emptyList());
        when(serverStoreRegistry.snapshotAll(5L, 100)).thenReturn(Collections.emptyMap());
        when(serverManager.get(5L)).thenReturn(protocolServer);
        when(protocolServer.sessionsSnapshot()).thenReturn(Collections.singletonList(
                new LinkedHashMap<String, Object>(Collections.singletonMap("client_id", "c1"))));

        GetServerManagementResp result = service().getOverview(5L, 10);

        assertThat(result.getSessions().size()).isEqualTo(1);
        assertThat(result.getPanels().size()).isEqualTo(1);
        Map<String, Object> panel = result.getPanels().get(0);
        assertThat(panel.get("type")).isEqualTo("table");
        assertThat(((Map<?, ?>) panel.get("source")).get("type")).isEqualTo("sessions");
    }

    @Test
    void overviewKeepsEmptyPanelsWhenNoSessions() {
        when(serverRepository.findById(5L)).thenReturn(Optional.of(server(null)));
        when(serverCacheRegistry.snapshot(5L)).thenReturn(Collections.emptyList());
        when(serverStoreRegistry.snapshotAll(5L, 100)).thenReturn(Collections.emptyMap());
        when(serverManager.get(5L)).thenReturn(protocolServer);
        when(protocolServer.sessionsSnapshot()).thenReturn(Collections.emptyList());

        GetServerManagementResp result = service().getOverview(5L, 10);

        assertThat(result.getPanels()).isEqualTo(Collections.emptyList());
        assertThat(result.getSessions()).isEqualTo(Collections.emptyList());
    }
}
