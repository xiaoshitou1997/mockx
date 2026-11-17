package io.mockx.config;

import io.mockx.entity.ServerEntity;
import io.mockx.enums.ServerStatus;
import io.mockx.repository.ServerRepository;
import io.mockx.service.ServerManager;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ServerStartupInitializerTest {

    @Test
    void recoversAllRunningServersAndToleratesSingleFailure() {
        ServerRepository repository = mock(ServerRepository.class);
        ServerManager manager = mock(ServerManager.class);
        ServerEntity first = server(1L);
        ServerEntity second = server(2L);
        when(repository.findByUserAndStatus(null, ServerStatus.RUNNING))
                .thenReturn(Arrays.asList(first, second));
        doThrow(new RuntimeException("port busy")).when(manager).start(second);

        assertDoesNotThrow(() -> new ServerStartupInitializer(repository, manager).run(null));

        verify(manager).start(first);
        verify(manager).start(second);
    }

    @Test
    void startAndApplyRunInTransactionForPostgresLobReads() throws Exception {
        // PostgreSQL 下 Endpoint/Scene 的 Map 字段为 @Lob(oid)，无事务读取会抛
        // "Large Objects may not be used in auto-commit mode"：
        // start 由启动恢复调用（无外层事务），apply 由 afterCommit 回调触发。
        Method start = ServerManager.class.getMethod("start", ServerEntity.class);
        Method apply = ServerManager.class.getMethod("apply", ServerEntity.class);
        assertNotNull(start.getAnnotation(Transactional.class), "start 必须开启事务");
        assertNotNull(apply.getAnnotation(Transactional.class), "apply 必须开启事务");
    }

    private static ServerEntity server(long id) {
        ServerEntity server = new ServerEntity();
        server.setId(id);
        server.setName("srv-" + id);
        server.setStatus(ServerStatus.RUNNING);
        return server;
    }
}
