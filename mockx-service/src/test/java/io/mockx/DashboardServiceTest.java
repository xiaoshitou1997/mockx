package io.mockx;
import org.junit.jupiter.api.BeforeAll;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.SerializationFeature;
import io.mockx.common.util.JsonUtils;
import io.mockx.common.util.MatchUtils;

import io.mockx.service.entity.enums.ProtocolEnum;
import io.mockx.service.response.dashboard.DashboardLog;
import io.mockx.service.response.dashboard.GetDashboardResp;
import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.entity.ServerEntity;
import io.mockx.service.entity.enums.ServerStatusEnum;
import io.mockx.common.error.ServiceException;
import io.mockx.service.service.protocol.log.RequestLogStatusEnum;
import io.mockx.service.repository.EndpointRepository;
import io.mockx.service.repository.RequestLogRepository;
import io.mockx.service.repository.SceneRepository;
import io.mockx.service.repository.ServerRepository;
import io.mockx.service.repository.UserRepository;
import io.mockx.service.service.security.UserPrincipal;
import io.mockx.service.service.DashboardService;
import io.mockx.service.service.ServerManager;
import io.mockx.service.service.ServerService;
import io.mockx.service.service.WorkspaceService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.data.domain.Pageable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.util.Collections;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import io.mockx.service.exception.ServerErrorCodeEnum;
import io.mockx.service.exception.WorkspaceErrorCodeEnum;

@ExtendWith(MockitoExtension.class)
class DashboardServiceTest {
    @BeforeAll
    static void initMappers() {
        JsonMapper mapper = JsonMapper.builder()
                .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
                .build();
        JsonUtils.setMapperForTesting(mapper);
        MatchUtils.setMapperForTesting(mapper);
    }

    @Mock private UserRepository userRepository;
    @Mock private ServerRepository serverRepository;
    @Mock private EndpointRepository endpointRepository;
    @Mock private SceneRepository sceneRepository;
    @Mock private RequestLogRepository requestLogRepository;
    @Mock private ServerManager serverManager;
    @Mock private WorkspaceService workspaceService;

    private DashboardService service;
    private EndpointEntity endpoint;

    @BeforeEach
    void setUp() {
        ServerService serverService = new ServerService(serverRepository, endpointRepository,
                sceneRepository, userRepository, serverManager, null, null, null, null);
        service = new DashboardService(userRepository, serverRepository, endpointRepository,
                sceneRepository, requestLogRepository, serverService, serverManager, workspaceService);

        ServerEntity server = new ServerEntity();
        server.setId(10L);
        server.setUserId(1L);
        server.setProtocol(ProtocolEnum.HTTP);
        server.setStatus(ServerStatusEnum.RUNNING);
        endpoint = new EndpointEntity();
        endpoint.setId(20L);
        endpoint.setServerId(10L);
        Map<String, Object> route = new LinkedHashMap<>();
        route.put("method", "GET");
        route.put("path", "/users");
        endpoint.setRoute(route);
        lenient().when(endpointRepository.findById(20L)).thenReturn(Optional.of(endpoint));
        lenient().when(serverRepository.findById(10L)).thenReturn(Optional.of(server));
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void endpointAggregatesMetricsForOwner() {
        authenticate(1L, "USER");
        Instant lastRequestAt = Instant.parse("2026-07-30T12:00:00Z");
        when(sceneRepository.countByEndpointId(20L)).thenReturn(3L);
        when(requestLogRepository.countByEndpointId(20L)).thenReturn(12L);
        when(requestLogRepository.countByEndpointIdAndStatus(20L, RequestLogStatusEnum.MATCHED))
                .thenReturn(9L);
        when(requestLogRepository.findLatestByEndpointId(20L)).thenReturn(lastRequestAt);

        GetDashboardResp view = service.getEndpointDashboard(20L);

        assertThat(view.getUsers()).isEqualTo(0L);
        assertThat(view.getServers()).isEqualTo(1L);
        assertThat(view.getRunningServers()).isEqualTo(1L);
        assertThat(view.getEndpoints()).isEqualTo(1L);
        assertThat(view.getScenes()).isEqualTo(3L);
        assertThat(view.getRequests()).isEqualTo(12L);
        assertThat(view.getMatchedRequests()).isEqualTo(9L);
        assertThat(view.getFailedRequests()).isEqualTo(3L);
        assertThat(view.getLastRequestAt()).isEqualTo(lastRequestAt);
        assertThat(view.getProtocolOverview().getProtocol()).isEqualTo("HTTP");
        assertThat(view.getTrendComparison()).isNull();
    }

    @Test
    void adminCanViewEndpointDashboard() {
        authenticate(99L, "SUPER");

        GetDashboardResp view = service.getEndpointDashboard(20L);

        assertThat(view.getServers()).isEqualTo(1L);
        assertThat(view.getEndpoints()).isEqualTo(1L);
    }

    @Test
    void otherUserCannotViewEndpointDashboard() {
        authenticate(2L, "USER");

        ServiceException exception = catchThrowableOfType(() -> service.getEndpointDashboard(20L), ServiceException.class);
        assertThat(exception).isNotNull();

        assertThat(exception.getErrorCode()).isEqualTo(ServerErrorCodeEnum.SERVER_FORBIDDEN);
        verifyNoInteractions(requestLogRepository);
    }

    @Test
    void mineScopesTotalsAndInsightsToSelectedWorkspace() {
        authenticate(2L, "USER");
        ServerEntity workspaceServer = new ServerEntity();
        workspaceServer.setId(30L);
        workspaceServer.setName("Shared API");
        workspaceServer.setWorkspaceId(7L);
        DashboardLog matched = requestLog(101L, 30L, RequestLogStatusEnum.MATCHED, 12L);
        DashboardLog failed = requestLog(102L, 30L, RequestLogStatusEnum.ERROR, 40L);
        DashboardLog deletedServerLog = requestLog(103L, 99L, RequestLogStatusEnum.ERROR, 20L);
        deletedServerLog.setServerName("Deleted Billing");
        when(serverRepository.countByWorkspaceId(7L)).thenReturn(2L);
        when(serverRepository.countByWorkspaceIdAndStatus(7L, ServerStatusEnum.RUNNING)).thenReturn(1L);
        when(endpointRepository.countByWorkspaceId(7L)).thenReturn(4L);
        when(sceneRepository.countByWorkspaceId(7L)).thenReturn(8L);
        when(requestLogRepository.countByWorkspaceId(7L)).thenReturn(20L);
        when(requestLogRepository.countByWorkspaceIdAndStatus(7L, RequestLogStatusEnum.MATCHED)).thenReturn(15L);
        // 环比窗口计数按调用顺序：先当前窗口后前一窗口
        when(requestLogRepository.countByWorkspaceIdAndCreatedAtRange(eq(7L), any(Instant.class), any(Instant.class)))
                .thenReturn(20L, 10L);
        when(requestLogRepository.countByWorkspaceIdAndCreatedAtRangeAndStatus(eq(7L), any(Instant.class),
                any(Instant.class), eq(RequestLogStatusEnum.MATCHED)))
                .thenReturn(15L, 8L);
        when(requestLogRepository.findDashboardByWorkspaceId(eq(7L), any(Instant.class), any(Pageable.class)))
                .thenReturn(Arrays.asList(failed, matched, deletedServerLog));
        when(serverRepository.findByUserAndStatus(org.mockito.ArgumentMatchers.eq(7L), org.mockito.ArgumentMatchers.isNull(), any(org.springframework.data.domain.Pageable.class)))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(Collections.singletonList(workspaceServer)));

        GetDashboardResp view = service.getMyDashboard(7L, 24);

        verify(workspaceService).requireRead(7L);
        assertThat(view.getServers()).isEqualTo(2L);
        assertThat(view.getRequests()).isEqualTo(20L);
        assertThat(view.getRangeHours()).isEqualTo(24);
        assertThat(view.getRequestTrend().size()).isEqualTo(24);
        assertThat(view.getProblemServers().size()).isEqualTo(1);
        assertThat(view.getProblemServers().get(0).getServerName()).isEqualTo("Shared API");
        assertThat(view.getRecentRequests().size()).isEqualTo(3);
        assertThat(view.getRecentRequests().get(2).getServerName()).isEqualTo("Deleted Billing");
        assertThat(view.getTrendComparison().getRequests()).isEqualTo(20L);
        assertThat(view.getTrendComparison().getRequestsPrev()).isEqualTo(10L);
        assertThat(view.getTrendComparison().getRequestsChangeRate()).isEqualTo(100.0);
        assertThat(view.getTrendComparison().getMatchedRequestsPrev()).isEqualTo(8L);
        assertThat(view.getTrendComparison().getFailedRequests()).isEqualTo(5L);
        assertThat(view.getTrendComparison().getFailedRequestsPrev()).isEqualTo(2L);
        assertThat(view.getTrendComparison().getFailedChangeRate()).isEqualTo(150.0);
        assertThat(view.getTrendComparison().getHitRateChangeRate()).isEqualTo(-6.3);
    }

    @Test
    void prevWindowWithoutRequestsYieldsNullRates() {
        authenticate(2L, "USER");
        when(requestLogRepository.countByWorkspaceId(7L)).thenReturn(6L);
        when(requestLogRepository.countByWorkspaceIdAndStatus(7L, RequestLogStatusEnum.MATCHED)).thenReturn(4L);
        when(requestLogRepository.countByWorkspaceIdAndCreatedAtRange(eq(7L), any(Instant.class), any(Instant.class)))
                .thenReturn(6L, 0L);
        when(requestLogRepository.countByWorkspaceIdAndCreatedAtRangeAndStatus(eq(7L), any(Instant.class),
                any(Instant.class), eq(RequestLogStatusEnum.MATCHED)))
                .thenReturn(4L, 0L);
        when(requestLogRepository.findDashboardByWorkspaceId(eq(7L), any(Instant.class), any(Pageable.class)))
                .thenReturn(Collections.emptyList());
        when(serverRepository.findByUserAndStatus(org.mockito.ArgumentMatchers.eq(7L), org.mockito.ArgumentMatchers.isNull(), any(org.springframework.data.domain.Pageable.class)))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(Collections.emptyList()));

        GetDashboardResp view = service.getMyDashboard(7L, 168);

        assertThat(view.getTrendComparison().getRequests()).isEqualTo(6L);
        assertThat(view.getTrendComparison().getRequestsPrev()).isEqualTo(0L);
        assertThat(view.getTrendComparison().getFailedRequests()).isEqualTo(2L);
        assertThat(view.getTrendComparison().getFailedRequestsPrev()).isEqualTo(0L);
        assertThat(view.getTrendComparison().getRequestsChangeRate()).isNull();
        assertThat(view.getTrendComparison().getFailedChangeRate()).isNull();
        assertThat(view.getTrendComparison().getHitRateChangeRate()).isNull();
    }

    @Test
    void mineRequiresWorkspaceContext() {
        authenticate(2L, "USER");

        ServiceException exception = catchThrowableOfType(() -> service.getMyDashboard(null, 168), ServiceException.class);
        assertThat(exception).isNotNull();

        assertThat(exception.getErrorCode()).isEqualTo(WorkspaceErrorCodeEnum.WORKSPACE_REQUIRED);
        verifyNoInteractions(workspaceService, requestLogRepository);
    }

    @Test
    void adminKeepsGlobalTotalsWithoutWorkspaceScope() {
        authenticate(99L, "SUPER");
        when(userRepository.count()).thenReturn(12L);
        when(serverRepository.count()).thenReturn(9L);
        when(serverRepository.countByStatus(ServerStatusEnum.RUNNING)).thenReturn(6L);
        when(endpointRepository.count()).thenReturn(18L);
        when(sceneRepository.count()).thenReturn(27L);
        when(requestLogRepository.count()).thenReturn(100L);
        when(requestLogRepository.countByStatus(RequestLogStatusEnum.MATCHED)).thenReturn(80L);
        when(requestLogRepository.findDashboardSince(any(Instant.class), any(Pageable.class)))
                .thenReturn(Collections.emptyList());
        when(requestLogRepository.countByCreatedAtRange(any(Instant.class), any(Instant.class)))
                .thenReturn(40L, 20L);
        when(requestLogRepository.countByCreatedAtRangeAndStatus(any(Instant.class), any(Instant.class),
                eq(RequestLogStatusEnum.MATCHED)))
                .thenReturn(30L, 16L);
        when(serverRepository.findAllNames(any(org.springframework.data.domain.Pageable.class))).thenReturn(Collections.emptyList());

        GetDashboardResp view = service.getAdminDashboard(168);

        assertThat(view.getUsers()).isEqualTo(12L);
        assertThat(view.getServers()).isEqualTo(9L);
        assertThat(view.getRequests()).isEqualTo(100L);
        assertThat(view.getMatchedRequests()).isEqualTo(80L);
        assertThat(view.getTrendComparison().getRequests()).isEqualTo(40L);
        assertThat(view.getTrendComparison().getRequestsPrev()).isEqualTo(20L);
        assertThat(view.getTrendComparison().getMatchedRequests()).isEqualTo(30L);
        assertThat(view.getTrendComparison().getMatchedRequestsPrev()).isEqualTo(16L);
        assertThat(view.getTrendComparison().getRequestsChangeRate()).isEqualTo(100.0);
        assertThat(view.getTrendComparison().getFailedChangeRate()).isEqualTo(150.0);
        assertThat(view.getTrendComparison().getHitRateChangeRate()).isEqualTo(-6.3);
        verifyNoInteractions(workspaceService);
    }

    private DashboardLog requestLog(Long id, Long serverId, RequestLogStatusEnum status, Long durationMs) {
        return new DashboardLog(id, serverId, null, ProtocolEnum.HTTP, status, durationMs, Instant.now());
    }

    private void authenticate(Long userId, String role) {
        UserPrincipal principal = new UserPrincipal(userId, "user-" + userId, role);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, Collections.emptyList()));
    }
}
