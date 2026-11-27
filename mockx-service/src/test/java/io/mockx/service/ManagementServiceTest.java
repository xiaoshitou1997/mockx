package io.mockx.service;

import org.springframework.data.domain.Sort;
import java.util.Optional;
import java.util.Collections;
import java.util.Arrays;
import io.mockx.dto.cache.CacheSnapshotItem;
import io.mockx.service.store.ServerStoreManager;
import io.mockx.service.cache.ServerCacheManager;
import io.mockx.entity.EndpointEntity;
import io.mockx.dto.server.ManagementOverviewView;
import io.mockx.enums.ServerStatus;
import io.mockx.enums.Protocol;
import io.mockx.entity.ServerEntity;
import io.mockx.common.error.ServiceException;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.protocol.ProtocolServer;
import io.mockx.repository.ServerRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Set;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ManagementServiceTest {

    @Mock ServerRepository serverRepository;
    @Mock ServerCacheManager serverCacheManager;
    @Mock ServerStoreManager serverStoreManager;
    @Mock RequestLogService requestLogService;
    @Mock ServerManager serverManager;
    @Mock ProtocolServer protocolServer;

    private ServerEntity server(String panelsJson) {
        ServerEntity s = new ServerEntity();
        s.setId(5L); s.setName("svc"); s.setProtocol(Protocol.HTTP); s.setHost("127.0.0.1"); s.setPort(8080);
        s.setStatus(ServerStatus.RUNNING); s.setSourceTemplateId(2L); s.setPanelsJson(panelsJson);
        return s;
    }

    @Test
    void overviewThrowsWhenServerMissing() {
        when(serverRepository.findById(9L)).thenReturn(Optional.empty());
        ServiceException e = assertThrows(ServiceException.class,
                () -> new ManagementService(serverRepository, serverCacheManager, serverStoreManager, requestLogService).overview(9L, 10));
        assertEquals(MockxErrorCodeEnum.SERVER_NOT_FOUND, e.getErrorCode());
    }

    @Test
    void overviewAggregatesCacheStoreAndPanels() {
        ServerEntity s = server("[{\"title\":\"inbox\"}]");
        when(serverRepository.findById(5L)).thenReturn(Optional.of(s));
        when(serverCacheManager.snapshot(5L)).thenReturn(Collections.singletonList(new CacheSnapshotItem("k", "v", 100L)));
        when(serverStoreManager.snapshotAll(5L, 100)).thenReturn(Collections.singletonMap("logs", Collections.emptyList()));

        ManagementOverviewView result = new ManagementService(serverRepository, serverCacheManager, serverStoreManager, requestLogService).overview(5L, 10);

        assertEquals("svc", result.getServer().getName());
        assertEquals(1, ((List<?>) result.getPanels()).size());
    }

    @Test
    void overviewWithNullPanelsJsonYieldsEmptyPanels() {
        when(serverRepository.findById(5L)).thenReturn(Optional.of(server(null)));
        when(serverCacheManager.snapshot(5L)).thenReturn(Collections.emptyList());
        when(serverStoreManager.snapshotAll(5L, 100)).thenReturn(Collections.emptyMap());

        ManagementOverviewView result = new ManagementService(serverRepository, serverCacheManager, serverStoreManager, requestLogService).overview(5L, 10);

        assertEquals(Collections.emptyList(), result.getPanels());
    }

    @Test
    void overviewWithInvalidPanelsJsonYieldsEmptyPanels() {
        when(serverRepository.findById(5L)).thenReturn(Optional.of(server("not-json{")));
        when(serverCacheManager.snapshot(5L)).thenReturn(Collections.emptyList());
        when(serverStoreManager.snapshotAll(5L, 100)).thenReturn(Collections.emptyMap());

        ManagementOverviewView result = new ManagementService(serverRepository, serverCacheManager, serverStoreManager, requestLogService).overview(5L, 10);

        assertEquals(Collections.emptyList(), result.getPanels());
    }

    @Test
    void overviewInjectsDefaultSessionsPanelWhenNoPanelsButSessionsExist() {
        when(serverRepository.findById(5L)).thenReturn(Optional.of(server(null)));
        when(serverCacheManager.snapshot(5L)).thenReturn(Collections.emptyList());
        when(serverStoreManager.snapshotAll(5L, 100)).thenReturn(Collections.emptyMap());
        when(serverManager.get(5L)).thenReturn(protocolServer);
        when(protocolServer.sessionsSnapshot()).thenReturn(Collections.singletonList(
                new LinkedHashMap<String, Object>(Collections.singletonMap("client_id", "c1"))));

        ManagementService service = new ManagementService(serverRepository, serverCacheManager,
                serverStoreManager, requestLogService, null, serverManager);
        ManagementOverviewView result = service.overview(5L, 10);

        assertEquals(1, result.getSessions().size());
        assertEquals(1, result.getPanels().size());
        Map<String, Object> panel = result.getPanels().get(0);
        assertEquals("table", panel.get("type"));
        assertEquals("sessions", ((Map<?, ?>) panel.get("source")).get("type"));
    }

    @Test
    void overviewKeepsEmptyPanelsWhenNoSessions() {
        when(serverRepository.findById(5L)).thenReturn(Optional.of(server(null)));
        when(serverCacheManager.snapshot(5L)).thenReturn(Collections.emptyList());
        when(serverStoreManager.snapshotAll(5L, 100)).thenReturn(Collections.emptyMap());
        when(serverManager.get(5L)).thenReturn(protocolServer);
        when(protocolServer.sessionsSnapshot()).thenReturn(Collections.emptyList());

        ManagementService service = new ManagementService(serverRepository, serverCacheManager,
                serverStoreManager, requestLogService, null, serverManager);
        ManagementOverviewView result = service.overview(5L, 10);

        assertEquals(Collections.emptyList(), result.getPanels());
        assertEquals(Collections.emptyList(), result.getSessions());
    }
}