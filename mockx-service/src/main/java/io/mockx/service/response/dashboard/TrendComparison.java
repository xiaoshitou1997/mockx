package io.mockx.service.response.dashboard;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;


@Schema(description = "仪表盘指标卡环比对比：当前窗口与等长前一窗口的请求量/命中/失败计数与环比变化率")
@Data
@AllArgsConstructor
public class TrendComparison {

    @Schema(description = "当前统计窗口内的请求总数")
    private long requests;

    @Schema(description = "等长的前一统计窗口内的请求总数")
    private long requestsPrev;

    @Schema(description = "请求量环比变化率（%），(当前-前一)/前一×100 保留 1 位小数；前一窗口无请求时为 null")
    private Double requestsChangeRate;

    @Schema(description = "当前统计窗口内命中场景的请求数")
    private long matchedRequests;

    @Schema(description = "前一统计窗口内命中场景的请求数")
    private long matchedRequestsPrev;

    @Schema(description = "当前统计窗口内未命中或失败的请求数，等于窗口请求数减命中数")
    private long failedRequests;

    @Schema(description = "前一统计窗口内未命中或失败的请求数")
    private long failedRequestsPrev;

    @Schema(description = "失败数环比变化率（%），口径同请求量环比；前一窗口无请求时为 null")
    private Double failedChangeRate;

    @Schema(description = "命中率环比变化率（%），基准为前一窗口命中率，保留 1 位小数；"
            + "当前或前一窗口无请求、或前一窗口命中率为 0 时为 null")
    private Double hitRateChangeRate;
}
