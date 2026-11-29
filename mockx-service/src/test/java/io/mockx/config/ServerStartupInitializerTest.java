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
        // Large text columns now use LONGVARCHAR/text (mapped at the dialect layer, no oid transaction constraint):
        // start performs the Netty bind outside the transaction (no network IO inside a transaction); status writes go through
        // ServerStatusStore in an independent small transaction;
        // apply is triggered by the afterCommit callback (no outer transaction) and keeps a REQUIRES_NEW read-only transaction.
        Method start = ServerManager.class.getMethod("start", ServerEntity.class);
        Method apply = ServerManager.class.getMethod("apply", ServerEntity.class);
        org.junit.jupiter.api.Assertions.assertNull(start.getAnnotation(Transactional.class),
                "start must not wrap the whole transaction (bind must run outside the transaction)");
        assertNotNull(apply.getAnnotation(Transactional.class), "apply keeps an independent read-only transaction");
    }

    private static ServerEntity server(long id) {
        ServerEntity server = new ServerEntity();
        server.setId(id);
        server.setName("srv-" + id);
        server.setStatus(ServerStatus.RUNNING);
        return server;
    }
}
