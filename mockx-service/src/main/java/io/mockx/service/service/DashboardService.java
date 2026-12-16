package io.mockx.service.service;

import io.mockx.service.response.dashboard.DashboardLog;
import io.mockx.service.response.dashboard.GetDashboardResp;
import io.mockx.service.response.dashboard.ProblemServer;
import io.mockx.service.response.dashboard.ProtocolBreakdown;
import io.mockx.service.response.dashboard.ProtocolOverview;
import io.mockx.service.response.dashboard.RequestLogSummary;
import io.mockx.service.response.dashboard.RequestStatusBreakdown;
import io.mockx.service.response.dashboard.RequestTrend;
import io.mockx.service.response.dashboard.TrendComparison;
import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.entity.ServerEntity;
import io.mockx.service.entity.enums.ProtocolEnum;
import io.mockx.service.entity.enums.ServerStatusEnum;
import io.mockx.common.error.Asserts;

import io.mockx.service.service.protocol.log.RequestLogStatusEnum;
import io.mockx.service.repository.EndpointRepository;
import io.mockx.service.repository.RequestLogRepository;
import io.mockx.service.repository.SceneRepository;
import io.mockx.service.repository.ServerRepository;
import io.mockx.service.repository.UserRepository;
import io.mockx.service.service.security.SecurityUtils;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.math.BigDecimal;
import java.math.RoundingMode;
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
    public GetDashboardResp getAdminDashboard(int requestedRangeHours) {
        Asserts.isTrue(SecurityUtils.isAdmin(), AdminErrorCodeEnum.DASHBOARD_FORBIDDEN);
        int rangeHours = normalizeRange(requestedRangeHours);
        Instant rangeStart = rangeStart(rangeHours);
        List<DashboardLog> rangeLogs = requestLogRepository.findDashboardSince(rangeStart, aggregateLimit());
        DashboardCounters counters = new DashboardCounters(userRepository.count(), serverRepository.count(),
                serverRepository.countByStatus(ServerStatusEnum.RUNNING), endpointRepository.count(), sceneRepository.count(),
                requestLogRepository.count(), requestLogRepository.countByStatus(RequestLogStatusEnum.MATCHED));
        return view(counters, requestLogRepository.findLatest(), null, rangeHours, rangeStart, rangeLogs,
                serverNameMap(serverRepository.findAllNames(PageRequest.of(0, ServerRepository.MAX_SERVER_ROWS))),
                trendComparison(rangeHours, null));
    }

    @Transactional(readOnly = true)
    public GetDashboardResp getMyDashboard(Long workspaceId, int requestedRangeHours) {
        Asserts.isTrue(workspaceId != null, WorkspaceErrorCodeEnum.WORKSPACE_REQUIRED);
        workspaceService.requireRead(workspaceId);
        int rangeHours = normalizeRange(requestedRangeHours);
        Instant rangeStart = rangeStart(rangeHours);
        List<DashboardLog> rangeLogs = requestLogRepository.findDashboardByWorkspaceId(workspaceId, rangeStart, aggregateLimit());
        DashboardCounters counters = new DashboardCounters(0, serverRepository.countByWorkspaceId(workspaceId),
                serverRepository.countByWorkspaceIdAndStatus(workspaceId, ServerStatusEnum.RUNNING),
                endpointRepository.countByWorkspaceId(workspaceId), sceneRepository.countByWorkspaceId(workspaceId),
                requestLogRepository.countByWorkspaceId(workspaceId),
                requestLogRepository.countByWorkspaceIdAndStatus(workspaceId, RequestLogStatusEnum.MATCHED));
        return view(counters, requestLogRepository.findLatestByWorkspaceId(workspaceId), null, rangeHours, rangeStart,
                rangeLogs, workspaceServerNames(workspaceId), trendComparison(rangeHours, workspaceId));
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
    public GetDashboardResp getServerDashboard(Long serverId) {
        ServerEntity server = serverService.getOrThrow(serverId);
        long requests = requestLogRepository.countByServerId(serverId);
        long matched = requestLogRepository.countByServerIdAndStatus(serverId, RequestLogStatusEnum.MATCHED);
        DashboardCounters counters = new DashboardCounters(0, 1, server.getStatus() == ServerStatusEnum.RUNNING ? 1 : 0,
                endpointRepository.countByServerId(serverId), sceneRepository.countByServerId(serverId), requests, matched);
        return basicView(counters, requestLogRepository.findLatestByServerId(serverId), protocolOverview(server));
    }

    @Transactional(readOnly = true)
    public GetDashboardResp getEndpointDashboard(Long endpointId) {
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

    private GetDashboardResp basicView(DashboardCounters counters, Instant lastRequestAt,
                                        ProtocolOverview protocolOverview) {
        return new GetDashboardResp(counters.users(), counters.servers(), counters.runningServers(),
                counters.endpoints(), counters.scenes(), counters.requests(),
                counters.matchedRequests(), counters.requests() - counters.matchedRequests(), lastRequestAt,
                protocolOverview, 0,
                Collections.emptyList(), Collections.emptyList(), Collections.emptyList(),
                Collections.emptyList(), Collections.emptyList(), null);
    }

    private GetDashboardResp view(DashboardCounters counters, Instant lastRequestAt,
                                   ProtocolOverview protocolOverview, int rangeHours, Instant rangeStart,
                                   List<DashboardLog> rangeLogs, Map<Long, String> serverNames,
                                   TrendComparison trendComparison) {
        return new GetDashboardResp(counters.users(), counters.servers(), counters.runningServers(),
                counters.endpoints(), counters.scenes(), counters.requests(),
                counters.matchedRequests(), counters.requests() - counters.matchedRequests(), lastRequestAt,
                protocolOverview, rangeHours,
                trend(rangeHours, rangeStart, rangeLogs), statusBreakdown(rangeLogs), protocolBreakdown(rangeLogs),
                problemServers(rangeLogs, serverNames), recentRequests(rangeLogs, serverNames), trendComparison);
    }

    private TrendComparison trendComparison(int rangeHours, Long workspaceId) {
        Instant now = Instant.now();
        Instant rangeStart = rangeStart(rangeHours);
        Instant prevStart = prevRangeStart(rangeHours, rangeStart);
        if (workspaceId == null) {
            return buildComparison(requestLogRepository.countByCreatedAtRange(rangeStart, now),
                    requestLogRepository.countByCreatedAtRangeAndStatus(rangeStart, now, RequestLogStatusEnum.MATCHED),
                    requestLogRepository.countByCreatedAtRange(prevStart, rangeStart),
                    requestLogRepository.countByCreatedAtRangeAndStatus(prevStart, rangeStart, RequestLogStatusEnum.MATCHED));
        }
        return buildComparison(requestLogRepository.countByWorkspaceIdAndCreatedAtRange(workspaceId, rangeStart, now),
                requestLogRepository.countByWorkspaceIdAndCreatedAtRangeAndStatus(workspaceId, rangeStart, now, RequestLogStatusEnum.MATCHED),
                requestLogRepository.countByWorkspaceIdAndCreatedAtRange(workspaceId, prevStart, rangeStart),
                requestLogRepository.countByWorkspaceIdAndCreatedAtRangeAndStatus(workspaceId, prevStart, rangeStart, RequestLogStatusEnum.MATCHED));
    }

    private TrendComparison buildComparison(long requests, long matchedRequests,
                                            long requestsPrev, long matchedRequestsPrev) {
        long failedRequests = requests - matchedRequests;
        long failedRequestsPrev = requestsPrev - matchedRequestsPrev;
        return new TrendComparison(requests, requestsPrev, changeRate(requests, requestsPrev),
                matchedRequests, matchedRequestsPrev, failedRequests, failedRequestsPrev,
                changeRate(failedRequests, failedRequestsPrev),
                hitRateChangeRate(requests, matchedRequests, requestsPrev, matchedRequestsPrev));
    }

    private Double changeRate(long current, long previous) {
        if (previous == 0L) {
            return null;
        }
        return roundRate((current - previous) * 100.0 / previous);
    }

    private Double hitRateChangeRate(long requests, long matchedRequests,
                                     long requestsPrev, long matchedRequestsPrev) {
        if (requests == 0L || requestsPrev == 0L || matchedRequestsPrev == 0L) {
            return null;
        }
        double hitRate = (double) matchedRequests / requests;
        double hitRatePrev = (double) matchedRequestsPrev / requestsPrev;
        return roundRate((hitRate / hitRatePrev - 1) * 100.0);
    }

    private Double roundRate(double value) {
        return BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP).doubleValue();
    }

    private Instant prevRangeStart(int rangeHours, Instant rangeStart) {
        if (rangeHours == DAY_RANGE_HOURS) {
            return rangeStart.minus(DAY_RANGE_HOURS, ChronoUnit.HOURS);
        }
        int days = rangeHours == MONTH_RANGE_HOURS ? 30 : 7;
        return rangeStart.atZone(ZoneId.systemDefault()).minusDays(days).toInstant();
    }

    private List<RequestTrend> trend(int rangeHours, Instant rangeStart, List<DashboardLog> logs) {
        int bucketCount = rangeHours == DAY_RANGE_HOURS ? DAY_RANGE_HOURS
                : rangeHours == MONTH_RANGE_HOURS ? 30 : 7;
        boolean hourly = rangeHours == DAY_RANGE_HOURS;
        Map<Instant, RequestTrend> buckets = new LinkedHashMap<>();
        for (int i = 0; i < bucketCount; i++) {
            Instant bucketStart = hourly ? rangeStart.plus(i, ChronoUnit.HOURS)
                    : rangeStart.atZone(ZoneId.systemDefault()).plusDays(i).toInstant();
            buckets.put(bucketStart, new RequestTrend(bucketStart, 0, 0, 0));
        }
        for (DashboardLog log : logs) {
            Instant bucketStart = normalizeBucket(log.getCreatedAt(), hourly);
            RequestTrend bucket = buckets.get(bucketStart);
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

    private List<RequestStatusBreakdown> statusBreakdown(List<DashboardLog> logs) {
        Map<RequestLogStatusEnum, Long> counts = new EnumMap<>(RequestLogStatusEnum.class);
        for (RequestLogStatusEnum status : RequestLogStatusEnum.values()) {
            counts.put(status, 0L);
        }
        for (DashboardLog log : logs) {
            counts.put(log.getStatus(), counts.get(log.getStatus()) + 1);
        }
        return counts.entrySet().stream()
                .map(entry -> new RequestStatusBreakdown(entry.getKey(), entry.getValue()))
                .collect(Collectors.toList());
    }

    private List<ProtocolBreakdown> protocolBreakdown(List<DashboardLog> logs) {
        Map<ProtocolEnum, Long> counts = new EnumMap<>(ProtocolEnum.class);
        for (DashboardLog log : logs) {
            counts.put(log.getProtocol(), counts.getOrDefault(log.getProtocol(), 0L) + 1);
        }
        return counts.entrySet().stream()
                .map(entry -> new ProtocolBreakdown(entry.getKey(), entry.getValue()))
                .sorted(Comparator.comparingLong(ProtocolBreakdown::getCount).reversed())
                .collect(Collectors.toList());
    }

    private List<ProblemServer> problemServers(List<DashboardLog> logs, Map<Long, String> serverNames) {
        Map<Long, ProblemServer> problems = new HashMap<>();
        for (DashboardLog log : logs) {
            if (!serverNames.containsKey(log.getServerId())) {
                continue;
            }
            ProblemServer problem = problems.computeIfAbsent(log.getServerId(), serverId ->
                    new ProblemServer(serverId, serverNames.get(serverId), 0, 0));
            problem.setRequests(problem.getRequests() + 1);
            if (log.getStatus() != RequestLogStatusEnum.MATCHED) {
                problem.setFailedRequests(problem.getFailedRequests() + 1);
            }
        }
        return problems.values().stream()
                .filter(problem -> problem.getFailedRequests() > 0)
                .sorted(Comparator.comparingLong(ProblemServer::getFailedRequests).reversed()
                        .thenComparing(ProblemServer::getServerId))
                .limit(PROBLEM_SERVER_LIMIT)
                .collect(Collectors.toList());
    }

    private List<RequestLogSummary> recentRequests(List<DashboardLog> logs, Map<Long, String> serverNames) {
        return logs.stream().limit(RECENT_REQUEST_LIMIT)
                .map(log -> new RequestLogSummary(log.getId(), log.getServerId(),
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

    private ProtocolOverview protocolOverview(ServerEntity server) {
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
        return new ProtocolOverview(protocol.name(), endpoints.size(), runningClients, subscriptions, groups);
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
