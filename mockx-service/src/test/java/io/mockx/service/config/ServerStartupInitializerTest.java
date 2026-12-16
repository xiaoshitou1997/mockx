package io.mockx.service.config;

import io.mockx.service.entity.ServerEntity;
import io.mockx.service.entity.enums.ServerStatusEnum;
import io.mockx.service.repository.ServerRepository;
import io.mockx.service.service.ServerManager;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.util.Arrays;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import io.mockx.service.config.ServerStartupInitializer;

class ServerStartupInitializerTest {

    @Test
    void recoversAllRunningServersAndToleratesSingleFailure() {
        ServerRepository repository = mock(ServerRepository.class);
        ServerManager manager = mock(ServerManager.class);
        ServerEntity first = server(1L);
        ServerEntity second = server(2L);
        when(repository.findByUserAndStatus(org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.eq(ServerStatusEnum.RUNNING), any(org.springframework.data.domain.Pageable.class)))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(Arrays.asList(first, second)));
        doThrow(new RuntimeException("port busy")).when(manager).start(second);

        assertThatCode(() -> new ServerStartupInitializer(repository, manager).run(null)).doesNotThrowAnyException();

        verify(manager).start(first);
        verify(manager).start(second);
    }

    @Test
    void applyStaysTransactionalAndStartRunsOutsideTransaction() throws Exception {
        Method start = ServerManager.class.getMethod("start", ServerEntity.class);
        Method apply = ServerManager.class.getMethod("apply", ServerEntity.class);
        org.junit.jupiter.api.Assertions.assertNull(start.getAnnotation(Transactional.class),
                "start must not wrap the whole transaction (bind must run outside the transaction)");
        assertThat(apply.getAnnotation(Transactional.class)).as("apply keeps an independent read-only transaction").isNotNull();
    }

    private static ServerEntity server(long id) {
        ServerEntity server = new ServerEntity();
        server.setId(id);
        server.setName("srv-" + id);
        server.setStatus(ServerStatusEnum.RUNNING);
        return server;
    }
}
