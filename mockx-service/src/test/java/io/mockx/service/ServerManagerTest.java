package io.mockx.service;

import io.mockx.protocol.diameter.codec.TestAvpDefinitions;
import io.mockx.entity.ServerEntity;
import io.mockx.enums.ServerStatusEnum;
import io.mockx.protocol.log.RequestLogSink;
import io.mockx.protocol.response.EndpointResponseResolver;
import io.mockx.repository.EndpointRepository;
import io.mockx.repository.SceneRepository;
import io.mockx.repository.ServerRepository;
import io.mockx.service.cache.ServerCacheRegistry;
import io.mockx.service.store.ServerStoreRegistry;
import org.junit.jupiter.api.Test;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.assertj.core.api.Assertions.assertThatCode;

class ServerManagerTest {

    @Test
    void stopToleratesCacheCleanupFailure() {
        ServerStatusStore serverStatusStore = mock(ServerStatusStore.class);
        ServerCacheRegistry cacheManager = mock(ServerCacheRegistry.class);
        doThrow(new RuntimeException("redis down")).when(cacheManager).clear(anyLong());
        ServerManager manager = manager(mock(ServerRepository.class), serverStatusStore, cacheManager,
                mock(ServerStoreRegistry.class));

        assertThatCode(() -> manager.stop(server(7L))).doesNotThrowAnyException();

        verify(serverStatusStore).update(7L, ServerStatusEnum.STOPPED);
    }

    @Test
    void destroyCacheToleratesRedisFailure() {
        ServerCacheRegistry cacheManager = mock(ServerCacheRegistry.class);
        ServerStoreRegistry storeManager = mock(ServerStoreRegistry.class);
        doThrow(new RuntimeException("redis down")).when(cacheManager).evict(anyLong());
        ServerManager manager = manager(mock(ServerRepository.class), mock(ServerStatusStore.class), cacheManager,
                storeManager);

        assertThatCode(() -> manager.destroyCache(7L)).doesNotThrowAnyException();
    }

    private static ServerManager manager(ServerRepository serverRepository,
                                         ServerStatusStore serverStatusStore,
                                         ServerCacheRegistry cacheManager,
                                         ServerStoreRegistry storeManager) {
        return new ServerManager(mock(EndpointRepository.class), mock(SceneRepository.class), serverRepository,
                serverStatusStore, mock(RequestLogSink.class), mock(EndpointResponseResolver.class),
                cacheManager, storeManager, TestAvpDefinitions.dictionary());
    }

    private static ServerEntity server(long id) {
        ServerEntity server = new ServerEntity();
        server.setId(id);
        server.setName("srv-" + id);
        return server;
    }
}
