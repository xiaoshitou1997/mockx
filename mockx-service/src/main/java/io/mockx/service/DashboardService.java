package io.mockx.service;

import io.mockx.dto.dashboard.DashboardLogRow;
import io.mockx.dto.dashboard.DashboardView;
import io.mockx.dto.dashboard.ProblemServerView;
import io.mockx.dto.dashboard.ProtocolBreakdownView;
import io.mockx.dto.dashboard.ProtocolOverviewView;
import io.mockx.dto.dashboard.RecentRequestView;
import io.mockx.dto.dashboard.RequestStatusBreakdownView;
import io.mockx.dto.dashboard.RequestTrendView;
import io.mockx.entity.EndpointEntity;
import io.mockx.entity.ServerEntity;
import io.mockx.enums.Protocol;
import io.mockx.enums.ServerStatus;
import io.mockx.common.error.ServiceException;
import io.mockx.exception.MockxErrorCodeEnum;

import io.mockx.protocol.log.RequestLogStatus;
import io.mockx.repository.EndpointRepository;
import io.mockx.repository.RequestLogRepository;
import io.mockx.repository.SceneRepository;
import io.mockx.repository.ServerRepository;
import io.mockx.repository.UserRepository;
import io.mockx.security.SecurityUtils;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class DashboardService {

    private static final int DEFAULT_RANGE_HOURS = 168;
    private static final int DAY_RANGE_HOURS = 24;
    private static final int MONTH_RANGE_HOURS = 720;
    private static final int RECENT_REQUEST_LIMIT = 6;
    private static final int PROBLEM_SERVER_LIMIT = 5;
    /** 时间窗内聚合行数硬上限：防止大流量窗口把全量投影行拉进内存（规范条款 21）。 */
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

    // readOnly 事务：纯读路径，声明只读语义（大文本列已走 LONGVARCHAR，无 oid 读取约束）
    @Transactional(readOnly = true)
    public DashboardView admin(int requestedRangeHours) {
        if (!SecurityUtils.isAdmin()) {
            throw new ServiceException(MockxErrorCodeEnum.DASHBOARD_FORBIDDEN);
        }
        int rangeHours = normalizeRange(requestedRangeHours);
        LocalDateTime rangeStart = rangeStart(rangeHours);
        List<DashboardLogRow> rangeLogs = requestLogRepository.findDashboardSince(rangeStart, aggregateLimit());
        return view(userRepository.count(), serverRepository.count(),
                serverRepository.countByStatus(ServerStatus.RUNNING), endpointRepository.count(), sceneRepository.count(),
                requestLogRepository.count(), requestLogRepository.countByStatus(RequestLogStatus.MATCHED),
                requestLogRepository.findLatest(), null, rangeHours, rangeStart, rangeLogs,
                serverNameMap(serverRepository.findAllNames()));
    }

    @Transactional(readOnly = true)
    public DashboardView mine(Long workspaceId, int requestedRangeHours) {
        if (workspaceId == null) {
            throw new ServiceException(MockxErrorCodeEnum.WORKSPACE_REQUIRED);
        }
        workspaceService.requireRead(workspaceId);
        int rangeHours = normalizeRange(requestedRangeHours);
        LocalDateTime rangeStart = rangeStart(rangeHours);
        List<DashboardLogRow> rangeLogs = requestLogRepository.findDashboardByWorkspaceId(workspaceId, rangeStart, aggregateLimit());
        return view(0, serverRepository.countByWorkspaceId(workspaceId),
                serverRepository.countByWorkspaceIdAndStatus(workspaceId, ServerStatus.RUNNING),
                endpointRepository.countByWorkspaceId(workspaceId), sceneRepository.countByWorkspaceId(workspaceId),
                requestLogRepository.countByWorkspaceId(workspaceId),
                requestLogRepository.countByWorkspaceIdAndStatus(workspaceId, RequestLogStatus.MATCHED),
                requestLogRepository.findLatestByWorkspaceId(workspaceId), null, rangeHours, rangeStart, rangeLogs,
                serverRepository.findByUserAndStatus(workspaceId, null).stream()
                        .collect(Collectors.toMap(ServerEntity::getId, ServerEntity::getName, (left, right) -> left)));
    }

    /** 名称映射只取 id/name 两列：admin 全表走投影查询，mine 为工作区有界集。 */
    private Map<Long, String> serverNameMap(List<ServerRepository.ServerNameView> servers) {
        return servers.stream().collect(Collectors.toMap(
                ServerRepository.ServerNameView::getId, ServerRepository.ServerNameView::getName, (left, right) -> left));
    }

    @Transactional(readOnly = true)
    public DashboardView server(Long serverId) {
        ServerEntity server = serverService.getOrThrow(serverId);
        long requests = requestLogRepository.countByServerId(serverId);
        long matched = requestLogRepository.countByServerIdAndStatus(serverId, RequestLogStatus.MATCHED);
        return basicView(0, 1, server.getStatus() == ServerStatus.RUNNING ? 1 : 0,
                endpointRepository.countByServerId(serverId), sceneRepository.countByServerId(serverId),
                requests, matched, requestLogRepository.findLatestByServerId(serverId), protocolOverview(server));
    }

    @Transactional(readOnly = true)
    public DashboardView endpoint(Long endpointId) {
        EndpointEntity endpoint = endpointRepository.findById(endpointId)
                .orElseThrow(() -> new ServiceException(MockxErrorCodeEnum.ENDPOINT_NOT_FOUND));
        ServerEntity server = serverService.getOrThrow(endpoint.getServerId());
        long requests = requestLogRepository.countByEndpointId(endpointId);
        long matched = requestLogRepository.countByEndpointIdAndStatus(endpointId, RequestLogStatus.MATCHED);
        return basicView(0, 1, server.getStatus() == ServerStatus.RUNNING ? 1 : 0,
                1, sceneRepository.countByEndpointId(endpointId), requests, matched,
                requestLogRepository.findLatestByEndpointId(endpointId), endpointOverview(endpoint, server));
    }

    private DashboardView basicView(long users, long servers, long runningServers, long endpoints, long scenes,
                                    long requests, long matchedRequests, LocalDateTime lastRequestAt,
                                    ProtocolOverviewView protocolOverview) {
        return new DashboardView(users, servers, runningServers, endpoints, scenes, requests,
                matchedRequests, requests - matchedRequests, lastRequestAt, protocolOverview, 0,
                Collections.emptyList(), Collections.emptyList(), Collections.emptyList(),
                Collections.emptyList(), Collections.emptyList());
    }

    private DashboardView view(long users, long servers, long runningServers, long endpoints, long scenes,
                               long requests, long matchedRequests, LocalDateTime lastRequestAt,
                               ProtocolOverviewView protocolOverview, int rangeHours, LocalDateTime rangeStart,
                               List<DashboardLogRow> rangeLogs, Map<Long, String> serverNames) {
        return new DashboardView(users, servers, runningServers, endpoints, scenes, requests,
                matchedRequests, requests - matchedRequests, lastRequestAt, protocolOverview, rangeHours,
                trend(rangeHours, rangeStart, rangeLogs), statusBreakdown(rangeLogs), protocolBreakdown(rangeLogs),
                problemServers(rangeLogs, serverNames), recentRequests(rangeLogs, serverNames));
    }

    private List<RequestTrendView> trend(int rangeHours, LocalDateTime rangeStart, List<DashboardLogRow> logs) {
        int bucketCount = rangeHours == DAY_RANGE_HOURS ? DAY_RANGE_HOURS
                : rangeHours == MONTH_RANGE_HOURS ? 30 : 7;
        boolean hourly = rangeHours == DAY_RANGE_HOURS;
        Map<LocalDateTime, RequestTrendView> buckets = new LinkedHashMap<>();
        for (int i = 0; i < bucketCount; i++) {
            LocalDateTime bucketStart = hourly ? rangeStart.plusHours(i) : rangeStart.plusDays(i);
            buckets.put(bucketStart, new RequestTrendView(bucketStart, 0, 0, 0));
        }
        for (DashboardLogRow log : logs) {
            LocalDateTime bucketStart = normalizeBucket(log.getCreatedAt(), hourly);
            RequestTrendView bucket = buckets.get(bucketStart);
            if (bucket == null) {
                continue;
            }
            bucket.setRequests(bucket.getRequests() + 1);
            if (log.getStatus() == RequestLogStatus.MATCHED) {
                bucket.setMatched(bucket.getMatched() + 1);
            } else {
                bucket.setFailed(bucket.getFailed() + 1);
            }
        }
        return new ArrayList<>(buckets.values());
    }

    private List<RequestStatusBreakdownView> statusBreakdown(List<DashboardLogRow> logs) {
        Map<RequestLogStatus, Long> counts = new EnumMap<>(RequestLogStatus.class);
        for (RequestLogStatus status : RequestLogStatus.values()) {
            counts.put(status, 0L);
        }
        for (DashboardLogRow log : logs) {
            counts.put(log.getStatus(), counts.get(log.getStatus()) + 1);
        }
        return counts.entrySet().stream()
                .map(entry -> new RequestStatusBreakdownView(entry.getKey(), entry.getValue()))
                .collect(Collectors.toList());
    }

    private List<ProtocolBreakdownView> protocolBreakdown(List<DashboardLogRow> logs) {
        Map<Protocol, Long> counts = new EnumMap<>(Protocol.class);
        for (DashboardLogRow log : logs) {
            counts.put(log.getProtocol(), counts.getOrDefault(log.getProtocol(), 0L) + 1);
        }
        return counts.entrySet().stream()
                .map(entry -> new ProtocolBreakdownView(entry.getKey(), entry.getValue()))
                .sorted(Comparator.comparingLong(ProtocolBreakdownView::getCount).reversed())
                .collect(Collectors.toList());
    }

    private List<ProblemServerView> problemServers(List<DashboardLogRow> logs, Map<Long, String> serverNames) {
        Map<Long, ProblemServerView> problems = new HashMap<>();
        for (DashboardLogRow log : logs) {
            if (!serverNames.containsKey(log.getServerId())) {
                continue;
            }
            ProblemServerView problem = problems.computeIfAbsent(log.getServerId(), serverId ->
                    new ProblemServerView(serverId, serverNames.get(serverId), 0, 0));
            problem.setRequests(problem.getRequests() + 1);
            if (log.getStatus() != RequestLogStatus.MATCHED) {
                problem.setFailedRequests(problem.getFailedRequests() + 1);
            }
        }
        return problems.values().stream()
                .filter(problem -> problem.getFailedRequests() > 0)
                .sorted(Comparator.comparingLong(ProblemServerView::getFailedRequests).reversed()
                        .thenComparing(ProblemServerView::getServerId))
                .limit(PROBLEM_SERVER_LIMIT)
                .collect(Collectors.toList());
    }

    private List<RecentRequestView> recentRequests(List<DashboardLogRow> logs, Map<Long, String> serverNames) {
        return logs.stream().limit(RECENT_REQUEST_LIMIT)
                .map(log -> new RecentRequestView(log.getId(), log.getServerId(),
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

    /** 聚合取数的分页上限（Pageable 仅用于钳制行数，不做翻页）。 */
    private Pageable aggregateLimit() {
        return PageRequest.of(0, MAX_AGGREGATE_ROWS);
    }

    private LocalDateTime rangeStart(int rangeHours) {
        LocalDateTime now = LocalDateTime.now();
        if (rangeHours == DAY_RANGE_HOURS) {
            return normalizeBucket(now, true).minusHours(DAY_RANGE_HOURS - 1L);
        }
        int days = rangeHours == MONTH_RANGE_HOURS ? 30 : 7;
        return normalizeBucket(now, false).minusDays(days - 1L);
    }

    private LocalDateTime normalizeBucket(LocalDateTime value, boolean hourly) {
        if (hourly) {
            return value.withMinute(0).withSecond(0).withNano(0);
        }
        return value.toLocalDate().atStartOfDay();
    }

    private ProtocolOverviewView protocolOverview(ServerEntity server) {
        List<EndpointEntity> endpoints = endpointRepository.findByServerIdOrderByIdDesc(server.getId());
        Map<String, Long> groups = new LinkedHashMap<>();
        Protocol protocol = server.getProtocol();
        for (EndpointEntity endpoint : endpoints) {
            Map<String, Object> route = endpoint.getRoute() == null ? Collections.emptyMap() : endpoint.getRoute();
            switch (protocol) {
                case HTTP:
                case COAP:
                    increment(groups, String.valueOf(route.get("method")));
                    break;
                case SNMP:
                    increment(groups, String.valueOf(route.get("pdu_type")));
                    break;
                case DIAMETER:
                    increment(groups, route.get("command_code") + "/" + route.get("application_id"));
                    break;
                case WEBSOCKET:
                    increment(groups, String.valueOf(route.get("path")));
                    break;
                case SMPP:
                    increment(groups, String.valueOf(route.get("command_id")));
                    break;
                case LDAP:
                    increment(groups, String.valueOf(route.get("operation")));
                    break;
                case RADIUS:
                    increment(groups, String.valueOf(route.get("code")));
                    break;
                default:
                    break;
            }
        }
        int runningClients = 0;
        int subscriptions = 0;
        return new ProtocolOverviewView(protocol.name(), endpoints.size(), runningClients, subscriptions, groups);
    }

    private ProtocolOverviewView endpointOverview(EndpointEntity endpoint, ServerEntity server) {
        return protocolOverview(server);
    }

    private void increment(Map<String, Long> groups, String key) {
        groups.put(key, groups.getOrDefault(key, 0L) + 1);
    }
}
