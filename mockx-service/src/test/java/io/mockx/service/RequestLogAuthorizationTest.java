package io.mockx.service;

import io.mockx.config.RequestLogProperties;
import io.mockx.common.web.Page;
import io.mockx.dto.requestlog.RequestLogQuery;
import io.mockx.dto.requestlog.RequestLogView;
import io.mockx.entity.RequestLogEntity;
import io.mockx.enums.Protocol;
import io.mockx.common.error.ServiceException;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.protocol.log.RequestLogStatus;
import io.mockx.repository.EndpointRepository;
import io.mockx.repository.RequestLogRepository;
import io.mockx.repository.SceneRepository;
import io.mockx.repository.ServerRepository;
import io.mockx.security.UserPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RequestLogAuthorizationTest {

    @Mock
    private RequestLogRepository requestLogRepository;
    @Mock
    private ThreadPoolTaskExecutor requestLogExecutor;
    @Mock
    private ServerRepository serverRepository;
    @Mock
    private EndpointRepository endpointRepository;
    @Mock
    private SceneRepository sceneRepository;
    @Mock
    private ServerService serverService;
    @Mock
    private WorkspaceService workspaceService;

    private RequestLogService service;

    @BeforeEach
    void setUp() {
        UserPrincipal principal = new UserPrincipal(7L, "user", "USER");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null));
        service = new RequestLogService(requestLogRepository, requestLogExecutor, serverRepository,
                endpointRepository, sceneRepository, serverService, workspaceService,
                new RequestLogProperties());
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void globalPageRequiresWorkspaceAccessAndRetainsDeletedServerSnapshot() {
        RequestLogEntity entity = requestLog(3L, 11L);
        when(requestLogRepository.findAll(anySpecification(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(Collections.singletonList(entity)));
        when(serverRepository.findAllById(Collections.singletonList(11L))).thenReturn(Collections.emptyList());

        Page<RequestLogView> result = service.page(3L, new RequestLogQuery());

        verify(workspaceService).requireRead(3L);
        assertEquals("checkout-mock", result.getRows().get(0).getServerName());
        assertFalse(result.getRows().get(0).isServerAvailable());
    }

    @Test
    void detailRejectsLogFromAnotherWorkspace() {
        when(requestLogRepository.findById(91L)).thenReturn(Optional.of(requestLog(4L, 11L)));

        ServiceException exception = assertThrows(ServiceException.class,
                () -> service.getInWorkspace(3L, 91L));

        assertEquals(MockxErrorCodeEnum.REQUEST_LOG_FORBIDDEN, exception.getErrorCode());
    }

    @Test
    void serverDetailRejectsLogThatBelongsToAnotherServer() {
        when(requestLogRepository.findById(91L)).thenReturn(Optional.of(requestLog(3L, 12L)));

        ServiceException exception = assertThrows(ServiceException.class,
                () -> service.getForServer(11L, 91L));

        verify(serverService).getOrThrow(11L);
        assertEquals(MockxErrorCodeEnum.REQUEST_LOG_NOT_FOUND, exception.getErrorCode());
    }

    @SuppressWarnings("unchecked")
    private Specification<RequestLogEntity> anySpecification() {
        return any(Specification.class);
    }

    private RequestLogEntity requestLog(Long workspaceId, Long serverId) {
        RequestLogEntity entity = new RequestLogEntity();
        entity.setId(91L);
        entity.setWorkspaceId(workspaceId);
        entity.setServerId(serverId);
        entity.setServerName("checkout-mock");
        entity.setTraceId("trace-91");
        entity.setProtocol(Protocol.HTTP);
        entity.setStatus(RequestLogStatus.MATCHED);
        entity.setDurationMs(12L);
        entity.setRequestPayload(Collections.singletonMap("path", "/orders"));
        entity.setCreatedAt(LocalDateTime.now());
        return entity;
    }
}
