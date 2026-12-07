package io.mockx.service.service;

import io.mockx.service.response.dashboard.DashboardLogItem;
import io.mockx.service.response.dashboard.GetDashboardResponse;
import io.mockx.service.response.dashboard.ProblemServerResponse;
import io.mockx.service.response.dashboard.ProtocolBreakdownResponse;
import io.mockx.service.response.dashboard.ProtocolOverviewResponse;
import io.mockx.service.response.dashboard.RecentRequestResponse;
import io.mockx.service.response.dashboard.RequestStatusBreakdownResponse;
import io.mockx.service.response.dashboard.RequestTrendResponse;
import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.entity.ServerEntity;
import io.mockx.service.enums.ProtocolEnum;
import io.mockx.service.enums.ServerStatusEnum;
import io.mockx.common.error.Asserts;

import io.mockx.service.protocol.log.RequestLogStatusEnum;
import io.mockx.service.repository.EndpointRepository;
import io.mockx.service.repository.RequestLogRepository;
import io.mockx.service.repository.SceneRepository;
import io.mockx.service.repository.ServerRepository;
import io.mockx.service.repository.UserRepository;
import io.mockx.service.security.SecurityUtils;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import io.mockx.service.exception.AdminErrorCodeEnum;
import io.mockx.service.exception.EndpointErrorCodeEnum;
import io.mockx.service.exception.WorkspaceErrorCodeEnum;

import io.mockx.service.service.ServerManager;
import io.mockx.service.service.ServerService;
import io.mockx.service.service.WorkspaceService;

@Service
public class DashboardService {

    private static final int DEFAULT_RANGE_HOURS = 168;
    private static final int DAY_RANGE_HOURS = 24;
    private static final int MONTH_RANGE_HOURS = 720;
    private static final int RECENT_REQUEST_LIMIT = 6;
    private static final int PROBLEM_SERVER_LIMIT = 5;

    private static final int MAX_AGGREGATE_ROWS = 20000;

    private final UserRepository userRepository;
    private final ServerRepository serverRepository;
    private final EndpointRepository endpointRepository;
    private final SceneRepository sceneRepository;
    private final RequestLogRepository requestLogRepository;
    private final ServerService serverService;
    private final ServerManager serverManager;
    private final WorkspaceService workspaceService;

    public DashboardService(UserRepository userRepository, ServerRepository serverRepository,
                            EndpointRepository endpointRepository, SceneRepository sceneRepository,
                            RequestLogRepository requestLogRepository, ServerService serverService,
                            ServerManager serverManager, WorkspaceService workspaceService) {
        this.userRepository = userRepository;
        this.serverRepository = serverRepository;
        this.endpointRepository = endpointRepository;
        this.sceneRepository = sceneRepository;
        this.requestLogRepository = requestLogRepository;
        this.serverService = serverService;
        this.serverManager = serverManager;
        this.workspaceService = workspaceService;
    }

    @Transactional(readOnly = true)
    public GetDashboardResponse getAdminDashboard(int requestedRangeHours) {
        Asserts.isTrue(SecurityUtils.isAdmin(), AdminErrorCodeEnum.DASHBOARD_FORBIDDEN);
        int rangeHours = normalizeRange(requestedRangeHours);
        Instant rangeStart = rangeStart(rangeHours);
        List<DashboardLogItem> rangeLogs = requestLogRepository.findDashboardSince(rangeStart, aggregateLimit());
        DashboardCounters counters = new DashboardCounters(userRepository.count(), serverRepository.count(),
                serverRepository.countByStatus(ServerStatusEnum.RUNNING), endpointRepository.count(), sceneRepository.count(),
                requestLogRepository.count(), requestLogRepository.countByStatus(RequestLogStatusEnum.MATCHED));
        return view(counters, requestLogRepository.findLatest(), null, rangeHours, rangeStart, rangeLogs,
                serverNameMap(serverRepository.findAllNames(PageRequest.of(0, ServerRepository.MAX_SERVER_ROWS))));
    }

    @Transactional(readOnly = true)
    public GetDashboardResponse getMyDashboard(Long workspaceId, int requestedRangeHours) {
        Asserts.isTrue(workspaceId != null, WorkspaceErrorCodeEnum.WORKSPACE_REQUIRED);
        workspaceService.requireRead(workspaceId);
        int rangeHours = normalizeRange(requestedRangeHours);
        Instant rangeStart = rangeStart(rangeHours);
        List<DashboardLogItem> rangeLogs = requestLogRepository.findDashboardByWorkspaceId(workspaceId, rangeStart, aggregateLimit());
        DashboardCounters counters = new DashboardCounters(0, serverRepository.countByWorkspaceId(workspaceId),
                serverRepository.countByWorkspaceIdAndStatus(workspaceId, ServerStatusEnum.RUNNING),
                endpointRepository.countByWorkspaceId(workspaceId), sceneRepository.countByWorkspaceId(workspaceId),
                requestLogRepository.countByWorkspaceId(workspaceId),
                requestLogRepository.countByWorkspaceIdAndStatus(workspaceId, RequestLogStatusEnum.MATCHED));
        return view(counters, requestLogRepository.findLatestByWorkspaceId(workspaceId), null, rangeHours, rangeStart,
                rangeLogs, workspaceServerNames(workspaceId));
    }

    private Map<Long, String> workspaceServerNames(Long workspaceId) {
        return serverRepository.findByUserAndStatus(workspaceId, null,
                        PageRequest.of(0, ServerRepository.MAX_SERVER_ROWS)).stream()
                .collect(Collectors.toMap(ServerEntity::getId, ServerEntity::getName, (left, right) -> left));
    }

    private Map<Long, String> serverNameMap(List<ServerRepository.ServerNameView> servers) {
        return servers.stream().collect(Collectors.toMap(
                ServerRepository.ServerNameView::getId, ServerRepository.ServerNameView::getName, (left, right) -> left));
    }

    @Transactional(readOnly = true)
    public GetDashboardResponse getServerDashboard(Long serverId) {
        ServerEntity server = serverService.getOrThrow(serverId);
        long requests = requestLogRepository.countByServerId(serverId);
        long matched = requestLogRepository.countByServerIdAndStatus(serverId, RequestLogStatusEnum.MATCHED);
        DashboardCounters counters = new DashboardCounters(0, 1, server.getStatus() == ServerStatusEnum.RUNNING ? 1 : 0,
                endpointRepository.countByServerId(serverId), sceneRepository.countByServerId(serverId), requests, matched);
        return basicView(counters, requestLogRepository.findLatestByServerId(serverId), protocolOverview(server));
    }

    @Transactional(readOnly = true)
    public GetDashboardResponse getEndpointDashboard(Long endpointId) {
        EndpointEntity endpoint = Asserts.notNull(endpointRepository.findById(endpointId).orElse(null),
                EndpointErrorCodeEnum.ENDPOINT_NOT_FOUND);
        ServerEntity server = serverService.getOrThrow(endpoint.getServerId());
        long requests = requestLogRepository.countByEndpointId(endpointId);
        long matched = requestLogRepository.countByEndpointIdAndStatus(endpointId, RequestLogStatusEnum.MATCHED);
        DashboardCounters counters = new DashboardCounters(0, 1, server.getStatus() == ServerStatusEnum.RUNNING ? 1 : 0,
                1, sceneRepository.countByEndpointId(endpointId), requests, matched);
        return basicView(counters, requestLogRepository.findLatestByEndpointId(endpointId), protocolOverview(server));
    }

    private record DashboardCounters(long users, long servers, long runningServers, long endpoints, long scenes,
                                     long requests, long matchedRequests) {
    }

    private GetDashboardResponse basicView(DashboardCounters counters, Instant lastRequestAt,
                                        ProtocolOverviewResponse protocolOverview) {
        return new GetDashboardResponse(counters.users(), counters.servers(), counters.runningServers(),
                counters.endpoints(), counters.scenes(), counters.requests(),
                counters.matchedRequests(), counters.requests() - counters.matchedRequests(), lastRequestAt,
                protocolOverview, 0,
                Collections.emptyList(), Collections.emptyList(), Collections.emptyList(),
                Collections.emptyList(), Collections.emptyList());
    }

    private GetDashboardResponse view(DashboardCounters counters, Instant lastRequestAt,
                                   ProtocolOverviewResponse protocolOverview, int rangeHours, Instant rangeStart,
                                   List<DashboardLogItem> rangeLogs, Map<Long, String> serverNames) {
        return new GetDashboardResponse(counters.users(), counters.servers(), counters.runningServers(),
                counters.endpoints(), counters.scenes(), counters.requests(),
                counters.matchedRequests(), counters.requests() - counters.matchedRequests(), lastRequestAt,
                protocolOverview, rangeHours,
                trend(rangeHours, rangeStart, rangeLogs), statusBreakdown(rangeLogs), protocolBreakdown(rangeLogs),
                problemServers(rangeLogs, serverNames), recentRequests(rangeLogs, serverNames));
    }

    private List<RequestTrendResponse> trend(int rangeHours, Instant rangeStart, List<DashboardLogItem> logs) {
        int bucketCount = rangeHours == DAY_RANGE_HOURS ? DAY_RANGE_HOURS
                : rangeHours == MONTH_RANGE_HOURS ? 30 : 7;
        boolean hourly = rangeHours == DAY_RANGE_HOURS;
        Map<Instant, RequestTrendResponse> buckets = new LinkedHashMap<>();
        for (int i = 0; i < bucketCount; i++) {
            Instant bucketStart = hourly ? rangeStart.plus(i, ChronoUnit.HOURS)
                    : rangeStart.atZone(ZoneId.systemDefault()).plusDays(i).toInstant();
            buckets.put(bucketStart, new RequestTrendResponse(bucketStart, 0, 0, 0));
        }
        for (DashboardLogItem log : logs) {
            Instant bucketStart = normalizeBucket(log.getCreatedAt(), hourly);
            RequestTrendResponse bucket = buckets.get(bucketStart);
            if (bucket == null) {
                continue;
            }
            bucket.setRequests(bucket.getRequests() + 1);
            if (log.getStatus() == RequestLogStatusEnum.MATCHED) {
                bucket.setMatched(bucket.getMatched() + 1);
            } else {
                bucket.setFailed(bucket.getFailed() + 1);
            }
        }
        return new ArrayList<>(buckets.values());
    }

    private List<RequestStatusBreakdownResponse> statusBreakdown(List<DashboardLogItem> logs) {
        Map<RequestLogStatusEnum, Long> counts = new EnumMap<>(RequestLogStatusEnum.class);
        for (RequestLogStatusEnum status : RequestLogStatusEnum.values()) {
            counts.put(status, 0L);
        }
        for (DashboardLogItem log : logs) {
            counts.put(log.getStatus(), counts.get(log.getStatus()) + 1);
        }
        return counts.entrySet().stream()
                .map(entry -> new RequestStatusBreakdownResponse(entry.getKey(), entry.getValue()))
                .collect(Collectors.toList());
    }

    private List<ProtocolBreakdownResponse> protocolBreakdown(List<DashboardLogItem> logs) {
        Map<ProtocolEnum, Long> counts = new EnumMap<>(ProtocolEnum.class);
        for (DashboardLogItem log : logs) {
            counts.put(log.getProtocol(), counts.getOrDefault(log.getProtocol(), 0L) + 1);
        }
        return counts.entrySet().stream()
                .map(entry -> new ProtocolBreakdownResponse(entry.getKey(), entry.getValue()))
                .sorted(Comparator.comparingLong(ProtocolBreakdownResponse::getCount).reversed())
                .collect(Collectors.toList());
    }

    private List<ProblemServerResponse> problemServers(List<DashboardLogItem> logs, Map<Long, String> serverNames) {
        Map<Long, ProblemServerResponse> problems = new HashMap<>();
        for (DashboardLogItem log : logs) {
            if (!serverNames.containsKey(log.getServerId())) {
                continue;
            }
            ProblemServerResponse problem = problems.computeIfAbsent(log.getServerId(), serverId ->
                    new ProblemServerResponse(serverId, serverNames.get(serverId), 0, 0));
            problem.setRequests(problem.getRequests() + 1);
            if (log.getStatus() != RequestLogStatusEnum.MATCHED) {
                problem.setFailedRequests(problem.getFailedRequests() + 1);
            }
        }
        return problems.values().stream()
                .filter(problem -> problem.getFailedRequests() > 0)
                .sorted(Comparator.comparingLong(ProblemServerResponse::getFailedRequests).reversed()
                        .thenComparing(ProblemServerResponse::getServerId))
                .limit(PROBLEM_SERVER_LIMIT)
                .collect(Collectors.toList());
    }

    private List<RecentRequestResponse> recentRequests(List<DashboardLogItem> logs, Map<Long, String> serverNames) {
        return logs.stream().limit(RECENT_REQUEST_LIMIT)
                .map(log -> new RecentRequestResponse(log.getId(), log.getServerId(),
                        serverNames.getOrDefault(log.getServerId(), log.getServerName()),
                        log.getProtocol(), log.getStatus(), log.getDurationMs(), log.getCreatedAt()))
                .collect(Collectors.toList());
    }

    private int normalizeRange(int rangeHours) {
        if (rangeHours == DAY_RANGE_HOURS || rangeHours == DEFAULT_RANGE_HOURS
                || rangeHours == MONTH_RANGE_HOURS) {
            return rangeHours;
        }
        return DEFAULT_RANGE_HOURS;
    }

    private Pageable aggregateLimit() {
        return PageRequest.of(0, MAX_AGGREGATE_ROWS);
    }

    private Instant rangeStart(int rangeHours) {
        Instant now = Instant.now();
        if (rangeHours == DAY_RANGE_HOURS) {
            return normalizeBucket(now, true).minus(DAY_RANGE_HOURS - 1L, ChronoUnit.HOURS);
        }
        int days = rangeHours == MONTH_RANGE_HOURS ? 30 : 7;
        return normalizeBucket(now, false).atZone(ZoneId.systemDefault()).minusDays(days - 1L).toInstant();
    }

    private Instant normalizeBucket(Instant value, boolean hourly) {
        ZonedDateTime local = value.atZone(ZoneId.systemDefault());
        if (hourly) {
            return local.truncatedTo(ChronoUnit.HOURS).toInstant();
        }
        return local.toLocalDate().atStartOfDay(ZoneId.systemDefault()).toInstant();
    }

    private ProtocolOverviewResponse protocolOverview(ServerEntity server) {
        List<EndpointEntity> endpoints = endpointRegistry(server);
        Map<String, Long> groups = new LinkedHashMap<>();
        ProtocolEnum protocol = server.getProtocol();
        for (EndpointEntity endpoint : endpoints) {
            String key = routeGroupKey(protocol, endpoint.getRoute());
            if (key != null) {
                increment(groups, key);
            }
        }
        int runningClients = 0;
        int subscriptions = 0;
        return new ProtocolOverviewResponse(protocol.name(), endpoints.size(), runningClients, subscriptions, groups);
    }

    private List<EndpointEntity> endpointRegistry(ServerEntity server) {
        return endpointRepository.findByServerIdOrderByIdDesc(server.getId());
    }

    private String routeGroupKey(ProtocolEnum protocol, Map<String, Object> route) {
        Map<String, Object> values = route == null ? Collections.emptyMap() : route;
        switch (protocol) {
            case HTTP:
            case COAP:
                return String.valueOf(values.get("method"));
            case SNMP:
                return String.valueOf(values.get("pdu_type"));
            case DIAMETER:
                return values.get("command_code") + "/" + values.get("application_id");
            case WEBSOCKET:
                return String.valueOf(values.get("path"));
            case SMPP:
                return String.valueOf(values.get("command_id"));
            case LDAP:
                return String.valueOf(values.get("operation"));
            case RADIUS:
                return String.valueOf(values.get("code"));
            default:
                return null;
        }
    }

    private void increment(Map<String, Long> groups, String key) {
        groups.put(key, groups.getOrDefault(key, 0L) + 1);
    }
}
