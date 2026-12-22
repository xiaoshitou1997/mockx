package io.mockx.service.service;

import io.mockx.service.entity.enums.ServerStatusEnum;
import io.mockx.service.repository.EndpointRepository;
import io.mockx.service.repository.RequestLogRepository;
import io.mockx.service.repository.SceneRepository;
import io.mockx.service.repository.ServerRepository;
import io.mockx.service.repository.UserRepository;
import io.mockx.service.repository.WorkspaceRepository;
import io.mockx.service.response.admin.GetPlatformStatsResp;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.mockx.service.service.protocol.log.RequestLogStatusEnum;
import io.mockx.service.response.admin.GetPlatformTrendResp;
import io.mockx.service.response.admin.PlatformTrendPoint;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;


/**
 * 平台仪表盘聚合（M2 管理台 /admin-api/stats）：跨全部工作区的 count/sum，
 * 不查业务明细（按既有表结构聚合；工作区/端点软删行由 @SoftDelete 自动过滤）。
 */
@Service
public class PlatformStatsService {

    private final UserRepository userRepository;
    private final WorkspaceRepository workspaceRepository;
    private final ServerRepository serverRepository;
    private final EndpointRepository endpointRepository;
    private final SceneRepository sceneRepository;
    private final RequestLogRepository requestLogRepository;

    public PlatformStatsService(UserRepository userRepository,
                                WorkspaceRepository workspaceRepository,
                                ServerRepository serverRepository,
                                EndpointRepository endpointRepository,
                                SceneRepository sceneRepository,
                                RequestLogRepository requestLogRepository) {
        this.userRepository = userRepository;
        this.workspaceRepository = workspaceRepository;
        this.serverRepository = serverRepository;
        this.endpointRepository = endpointRepository;
        this.sceneRepository = sceneRepository;
        this.requestLogRepository = requestLogRepository;
    }

    /** 窗口环比变化率（%）：基准为 0 或 null 时无基准（null，前端隐藏徽标）。 */
    private Double changeRate(long current, Long previous) {
        if (previous == null || previous == 0L) {
            return null;
        }
        return Math.round((current - previous) * 1000.0 / previous) / 10.0;
    }

    /**
     * 平台聚合统计（2026-12-22 V2 运营驾驶舱）：实体盘点 + 窗口口径请求指标（rangeHours 联动，
     * 含上一窗口环比基准）+ 状态/协议分布。命中率与变化率窗口无请求时为 null。
     */
    @Transactional(readOnly = true)
    public GetPlatformStatsResp stats(int rangeHours) {
        int hours = Math.min(Math.max(rangeHours, 1), 24 * 90);
        Instant now = Instant.now();
        Instant start = now.minus(hours, ChronoUnit.HOURS);
        Instant prevStart = start.minus(hours, ChronoUnit.HOURS);

        long requests = requestLogRepository.countSince(start);
        long hits = requestLogRepository.countSinceAndStatus(start, RequestLogStatusEnum.MATCHED);
        long misses = requests - hits;
        long prevRequests = requestLogRepository.countByCreatedAtRange(prevStart, start);
        long prevHits = requestLogRepository.countByCreatedAtRangeAndStatus(prevStart, start, RequestLogStatusEnum.MATCHED);
        long prevMisses = prevRequests - prevHits;
        Double hitRate = requests == 0L ? null : Math.round(hits * 1000.0 / requests) / 10.0;
        Double prevHitRate = prevRequests == 0L ? null : Math.round(prevHits * 1000.0 / prevRequests) / 10.0;
        Double hitRateChangeRate = hitRate == null || prevHitRate == null
                ? null
                : Math.round((hitRate - prevHitRate) * 1000.0 * 10) / 10.0;

        List<GetPlatformStatsResp.StatusSlice> statusBreakdown = new ArrayList<>();
        for (RequestLogStatusEnum status : RequestLogStatusEnum.values()) {
            statusBreakdown.add(new GetPlatformStatsResp.StatusSlice(
                    status.name(), requestLogRepository.countSinceAndStatus(start, status)));
        }
        List<GetPlatformStatsResp.ProtocolSlice> protocolBreakdown = new ArrayList<>();
        requestLogRepository.countSinceGroupByProtocol(start).forEach(row ->
                protocolBreakdown.add(new GetPlatformStatsResp.ProtocolSlice(
                        String.valueOf(row[0]), ((Number) row[1]).longValue())));
        protocolBreakdown.sort(Comparator.comparingLong(GetPlatformStatsResp.ProtocolSlice::count).reversed());

        return new GetPlatformStatsResp(
                userRepository.count(),
                workspaceRepository.count(),
                serverRepository.count(),
                endpointRepository.count(),
                sceneRepository.count(),
                hours,
                requests,
                serverRepository.countByStatus(ServerStatusEnum.RUNNING),
                serverRepository.countByStatus(ServerStatusEnum.STOPPED),
                hits,
                misses,
                hitRate,
                prevRequests == 0L ? null : prevRequests,
                changeRate(requests, prevRequests == 0L ? null : prevRequests),
                prevRequests == 0L ? null : prevMisses,
                changeRate(misses, prevRequests == 0L ? null : prevMisses),
                statusBreakdown,
                protocolBreakdown);
    }

    /** 近 N 天逐日平台趋势（M3 仪表盘丰富化 2026-12-21）：注册/请求/命中按日聚合，空缺日补零，日期连续升序。 */
    @Transactional(readOnly = true)
    public GetPlatformTrendResp trend(int days) {
        int n = Math.min(Math.max(days, 1), 90);
        LocalDate today = LocalDate.now();
        LocalDate start = today.minusDays(n - 1L);
        Instant since = start.atStartOfDay(ZoneId.systemDefault()).toInstant();
        Map<String, long[]> reqByDate = new HashMap<>();
        for (Object[] row : requestLogRepository.countDailyByStatusSince(since)) {
            String d = String.valueOf(row[0]);
            String status = String.valueOf(row[1]);
            long c = ((Number) row[2]).longValue();
            long[] arr = reqByDate.computeIfAbsent(d, k -> new long[3]);
            arr[0] += c;
            if ("MATCHED".equals(status)) { arr[1] += c; } else { arr[2] += c; }
        }
        Map<String, Long> regByDate = new HashMap<>();
        for (Object[] row : userRepository.countDailySince(since)) {
            regByDate.put(String.valueOf(row[0]), ((Number) row[1]).longValue());
        }
        List<PlatformTrendPoint> points = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            String key = start.plusDays(i).toString();
            long[] arr = reqByDate.getOrDefault(key, new long[3]);
            points.add(new PlatformTrendPoint(key, regByDate.getOrDefault(key, 0L), arr[0], arr[1], arr[2]));
        }
        return new GetPlatformTrendResp(points);
    }
}
