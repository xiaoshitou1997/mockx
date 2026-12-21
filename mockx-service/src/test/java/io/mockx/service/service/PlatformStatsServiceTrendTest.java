package io.mockx.service.service;

import io.mockx.service.repository.EndpointRepository;
import io.mockx.service.repository.RequestLogRepository;
import io.mockx.service.repository.ServerRepository;
import io.mockx.service.repository.UserRepository;
import io.mockx.service.repository.WorkspaceRepository;
import io.mockx.service.response.admin.GetPlatformTrendResp;
import io.mockx.service.service.protocol.log.RequestLogStatusEnum;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/** 平台趋势聚合（M3 仪表盘丰富化）：逐日补零、命中/未命中口径拆分、日期连续升序。 */
@ExtendWith(MockitoExtension.class)
class PlatformStatsServiceTrendTest {

    @Mock private UserRepository userRepository;
    @Mock private WorkspaceRepository workspaceRepository;
    @Mock private ServerRepository serverRepository;
    @Mock private EndpointRepository endpointRepository;
    @Mock private RequestLogRepository requestLogRepository;

    @InjectMocks private PlatformStatsService service;

    @Test
    void trendFillsMissingDaysAndSplitsStatus() {
        String today = LocalDate.now().toString();
        String yesterday = LocalDate.now().minusDays(1).toString();
        Instant since = LocalDate.now().minusDays(2).atStartOfDay(ZoneId.systemDefault()).toInstant();
        when(requestLogRepository.countDailyByStatusSince(since)).thenReturn(List.<Object[]>of(
                new Object[]{yesterday, RequestLogStatusEnum.MATCHED.name(), 7L},
                new Object[]{yesterday, RequestLogStatusEnum.ENDPOINT_MISS.name(), 3L},
                new Object[]{today, RequestLogStatusEnum.ERROR.name(), 5L}));
        when(userRepository.countDailySince(since)).thenReturn(List.<Object[]>of(
                new Object[]{today, 4L}));

        GetPlatformTrendResp resp = service.trend(3);

        assertThat(resp.points()).hasSize(3);
        assertThat(resp.points().get(0).date()).isEqualTo(LocalDate.now().minusDays(2).toString());
        assertThat(resp.points().get(0).requests()).isZero();
        // 昨日：命中 7 / 未命中与失败 3
        assertThat(resp.points().get(1).hits()).isEqualTo(7);
        assertThat(resp.points().get(1).missesAndErrors()).isEqualTo(3);
        assertThat(resp.points().get(1).registrations()).isZero();
        // 今日：注册 4 / 命中 0 / 未命中与失败 5
        assertThat(resp.points().get(2).registrations()).isEqualTo(4);
        assertThat(resp.points().get(2).hits()).isZero();
        assertThat(resp.points().get(2).missesAndErrors()).isEqualTo(5);
    }
}
