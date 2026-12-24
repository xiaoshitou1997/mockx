package io.mockx.service.service;

import io.mockx.service.service.protocol.diameter.codec.TestAvpDefinitions;
import io.mockx.service.entity.ServerEntity;
import io.mockx.service.entity.enums.ServerStatusEnum;
import io.mockx.service.service.protocol.log.RequestLogSink;
import io.mockx.service.service.protocol.resolution.EndpointResponseResolver;
import io.mockx.service.repository.EndpointRepository;
import io.mockx.service.repository.SceneRepository;
import io.mockx.service.repository.ServerRepository;
import io.mockx.service.service.protocol.cache.ServerCacheRegistry;
import io.mockx.service.service.protocol.store.ServerStoreRegistry;
import org.junit.jupiter.api.Test;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.assertj.core.api.Assertions.assertThatCode;
import io.mockx.service.service.protocol.cache.ServerCacheRegistry;
import io.mockx.service.service.ServerManager;
import io.mockx.service.service.ServerStatusStore;
import io.mockx.service.service.protocol.store.ServerStoreRegistry;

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
        return new ServerManager(mock(EndpointRepository.class),
                mock(io.mockx.service.repository.WorkspaceRepository.class),
                mock(io.mockx.service.repository.WorkspaceMemberRepository.class),
                mock(SceneRepository.class), serverRepository,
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
