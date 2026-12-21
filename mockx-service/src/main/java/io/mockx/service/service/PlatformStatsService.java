package io.mockx.service.service;

import io.mockx.service.entity.enums.ServerStatusEnum;
import io.mockx.service.repository.EndpointRepository;
import io.mockx.service.repository.RequestLogRepository;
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
import java.util.ArrayList;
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
    private final RequestLogRepository requestLogRepository;

    public PlatformStatsService(UserRepository userRepository,
                                WorkspaceRepository workspaceRepository,
                                ServerRepository serverRepository,
                                EndpointRepository endpointRepository,
                                RequestLogRepository requestLogRepository) {
        this.userRepository = userRepository;
        this.workspaceRepository = workspaceRepository;
        this.serverRepository = serverRepository;
        this.endpointRepository = endpointRepository;
        this.requestLogRepository = requestLogRepository;
    }

    @Transactional(readOnly = true)
    public GetPlatformStatsResp stats() {
        Instant todayStart = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant();
        long hits = requestLogRepository.countSinceAndStatus(todayStart, RequestLogStatusEnum.MATCHED);
        long todayTotal = requestLogRepository.countSince(todayStart);
        return new GetPlatformStatsResp(
                userRepository.count(),
                workspaceRepository.count(),
                serverRepository.count(),
                endpointRepository.count(),
                requestLogRepository.countSince(todayStart),
                serverRepository.countByStatus(ServerStatusEnum.RUNNING),
                serverRepository.countByStatus(ServerStatusEnum.STOPPED),
                hits,
                todayTotal - hits);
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
