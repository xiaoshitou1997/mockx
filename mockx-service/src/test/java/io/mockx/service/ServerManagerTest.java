package io.mockx.service;

import io.mockx.entity.ServerEntity;
import io.mockx.enums.ServerStatus;
import io.mockx.protocol.log.RequestLogSink;
import io.mockx.protocol.response.EndpointResponseResolver;
import io.mockx.repository.EndpointRepository;
import io.mockx.repository.SceneRepository;
import io.mockx.repository.ServerRepository;
import io.mockx.service.cache.ServerCacheManager;
import io.mockx.service.store.ServerStoreManager;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class ServerManagerTest {

    @Test
    void stopToleratesCacheCleanupFailure() {
        ServerStatusStore serverStatusStore = mock(ServerStatusStore.class);
        ServerCacheManager cacheManager = mock(ServerCacheManager.class);
        doThrow(new RuntimeException("redis down")).when(cacheManager).clear(anyLong());
        ServerManager manager = manager(mock(ServerRepository.class), serverStatusStore, cacheManager,
                mock(ServerStoreManager.class));

        assertDoesNotThrow(() -> manager.stop(server(7L)));

        // 状态写入经 ServerStatusStore 独立小事务（REQUIRES_NEW），不再直连 repository
        verify(serverStatusStore).update(7L, ServerStatus.STOPPED);
    }

    @Test
    void destroyCacheToleratesRedisFailure() {
        ServerCacheManager cacheManager = mock(ServerCacheManager.class);
        ServerStoreManager storeManager = mock(ServerStoreManager.class);
        doThrow(new RuntimeException("redis down")).when(cacheManager).evict(anyLong());
        ServerManager manager = manager(mock(ServerRepository.class), mock(ServerStatusStore.class), cacheManager,
                storeManager);

        assertDoesNotThrow(() -> manager.destroyCache(7L));
    }

    private static ServerManager manager(ServerRepository serverRepository,
                                         ServerStatusStore serverStatusStore,
                                         ServerCacheManager cacheManager,
                                         ServerStoreManager storeManager) {
        return new ServerManager(mock(EndpointRepository.class), mock(SceneRepository.class), serverRepository,
                serverStatusStore, mock(RequestLogSink.class), mock(EndpointResponseResolver.class),
                cacheManager, storeManager);
    }

    private static ServerEntity server(long id) {
        ServerEntity server = new ServerEntity();
        server.setId(id);
        server.setName("srv-" + id);
        return server;
    }
}
