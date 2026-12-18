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

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.time.ZoneId;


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
        List<Object[]> quotaRows = userRepository.sumQuotas();
        Object[] quotaSums = quotaRows.isEmpty() ? new Object[]{null, null, null} : quotaRows.get(0);
        Instant todayStart = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant();
        return new GetPlatformStatsResp(
                userRepository.count(),
                workspaceRepository.count(),
                serverRepository.count(),
                endpointRepository.count(),
                requestLogRepository.countSince(todayStart),
                serverRepository.countByStatus(ServerStatusEnum.RUNNING),
                serverRepository.countByStatus(ServerStatusEnum.STOPPED),
                asLong(quotaSums[0]),
                asLong(quotaSums[1]),
                asLong(quotaSums[2]));
    }

    /** SUM 对全 NULL 列返回 null（未配置=不限额），按 0 计入汇总。 */
    private static long asLong(Object v) {
        return v == null ? 0L : ((Number) v).longValue();
    }
}
