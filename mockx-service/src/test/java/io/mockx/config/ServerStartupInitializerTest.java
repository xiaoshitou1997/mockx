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
    void applyStaysTransactionalAndStartRunsOutsideTransaction() throws Exception {
        // 大文本列已走 LONGVARCHAR/text（方言层映射，无 oid 事务约束）：
        // start 在事务外执行 Netty bind（事务内不做网络 IO），状态写入经 ServerStatusStore 独立小事务；
        // apply 由 afterCommit 回调触发（无外层事务），保持 REQUIRES_NEW 只读事务。
        Method start = ServerManager.class.getMethod("start", ServerEntity.class);
        Method apply = ServerManager.class.getMethod("apply", ServerEntity.class);
        org.junit.jupiter.api.Assertions.assertNull(start.getAnnotation(Transactional.class),
                "start 不得包整段事务（bind 须在事务外执行）");
        assertNotNull(apply.getAnnotation(Transactional.class), "apply 保持独立只读事务");
    }

    private static ServerEntity server(long id) {
        ServerEntity server = new ServerEntity();
        server.setId(id);
        server.setName("srv-" + id);
        server.setStatus(ServerStatus.RUNNING);
        return server;
    }
}
