package io.mockx.service.service;
import org.junit.jupiter.api.BeforeAll;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.SerializationFeature;
import io.mockx.common.util.JsonUtils;
import io.mockx.common.util.MatchUtils;

import io.mockx.service.config.RequestLogProperties;
import io.mockx.common.web.PageResp;
import io.mockx.service.request.requestlog.PageRequestLogsReq;
import io.mockx.service.response.requestlog.PageRequestLogItem;
import io.mockx.service.entity.RequestLogEntity;
import io.mockx.service.entity.enums.ProtocolEnum;
import io.mockx.common.error.ServiceException;
import io.mockx.service.service.protocol.log.RequestLogStatusEnum;
import io.mockx.service.repository.EndpointRepository;
import io.mockx.service.repository.RequestLogRepository;
import io.mockx.service.repository.SceneRepository;
import io.mockx.service.repository.ServerRepository;
import io.mockx.service.service.security.UserPrincipal;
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

import java.time.Instant;
import java.util.Collections;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import io.mockx.service.exception.RequestLogErrorCodeEnum;
import io.mockx.service.service.RequestLogService;
import io.mockx.service.service.ServerService;
import io.mockx.service.service.WorkspaceService;

@ExtendWith(MockitoExtension.class)
class RequestLogAuthorizationTest {
    @BeforeAll
    static void initMappers() {
        JsonMapper mapper = JsonMapper.builder()
                .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
                .build();
        JsonUtils.setMapperForTesting(mapper);
        MatchUtils.setMapperForTesting(mapper);
    }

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

        PageResp<PageRequestLogItem> result = service.page(3L, new PageRequestLogsReq());

        verify(workspaceService).requireRead(3L);
        assertThat(result.getItems().get(0).getServerName()).isEqualTo("checkout-mock");
        assertThat(result.getItems().get(0).isServerAvailable()).isFalse();
    }

    @Test
    void detailRejectsLogFromAnotherWorkspace() {
        when(requestLogRepository.findById(91L)).thenReturn(Optional.of(requestLog(4L, 11L)));

        ServiceException exception = catchThrowableOfType(() -> service.getInWorkspace(3L, 91L), ServiceException.class);
        assertThat(exception).isNotNull();

        assertThat(exception.getErrorCode()).isEqualTo(RequestLogErrorCodeEnum.REQUEST_LOG_FORBIDDEN);
    }

    @Test
    void serverDetailRejectsLogThatBelongsToAnotherServer() {
        when(requestLogRepository.findById(91L)).thenReturn(Optional.of(requestLog(3L, 12L)));

        ServiceException exception = catchThrowableOfType(() -> service.getForServer(11L, 91L), ServiceException.class);
        assertThat(exception).isNotNull();

        verify(serverService).getOrThrow(11L);
        assertThat(exception.getErrorCode()).isEqualTo(RequestLogErrorCodeEnum.REQUEST_LOG_NOT_FOUND);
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
        entity.setProtocol(ProtocolEnum.HTTP);
        entity.setStatus(RequestLogStatusEnum.MATCHED);
        entity.setDurationMs(12L);
        entity.setRequestPayload(Collections.singletonMap("path", "/orders"));
        entity.setCreatedAt(Instant.now());
        return entity;
    }
}
