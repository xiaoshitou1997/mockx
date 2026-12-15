package io.mockx.service.response.dashboard;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.Instant;
import java.util.List;

import io.mockx.service.response.dashboard.ProblemServer;
import io.mockx.service.response.dashboard.ProtocolBreakdown;
import io.mockx.service.response.dashboard.ProtocolOverview;
import io.mockx.service.response.dashboard.RequestLogSummary;
import io.mockx.service.response.dashboard.RequestStatusBreakdown;
import io.mockx.service.response.dashboard.RequestTrend;

@Schema(description = "总览统计响应，包含平台或工作区的资源计数、请求量指标与趋势分布")
@Data
@AllArgsConstructor
public class GetDashboardResp {

    @Schema(description = "用户总数，仅管理端全局视图统计，其余视图为 0")
    private long users;

    @Schema(description = "服务器总数，按当前统计范围计算")
    private long servers;

    @Schema(description = "运行中（RUNNING）状态的服务器数量")
    private long runningServers;

    @Schema(description = "端点总数，按当前统计范围计算")
    private long endpoints;

    @Schema(description = "场景总数，按当前统计范围计算")
    private long scenes;

    @Schema(description = "请求日志总数，按当前统计范围计算")
    private long requests;

    @Schema(description = "命中场景的请求数量")
    private long matchedRequests;

    @Schema(description = "未命中或失败的请求数量，等于请求总数减去命中数量")
    private long failedRequests;

    @Schema(description = "最近一次请求的时间，统计范围内无请求时为空")
    private Instant lastRequestAt;

    @Schema(description = "协议维度概览，仅服务器与端点视图返回，其余视图为空")
    private ProtocolOverview protocolOverview;

    @Schema(description = "趋势统计的时间窗长度（小时），取值 24/168/720，超出取值范围的入参回退为 168；非趋势视图为 0")
    private int rangeHours;

    @Schema(description = "时间窗内按时间桶聚合的请求趋势，非趋势视图为空列表")
    private List<RequestTrend> requestTrend;

    @Schema(description = "时间窗内按请求状态聚合的数量分布，非趋势视图为空列表")
    private List<RequestStatusBreakdown> statusBreakdown;

    @Schema(description = "时间窗内按协议聚合的请求数量分布，按数量倒序，非趋势视图为空列表")
    private List<ProtocolBreakdown> protocolBreakdown;

    @Schema(description = "时间窗内存在失败请求的问题服务器列表，按失败数倒序并限量返回，非趋势视图为空列表")
    private List<ProblemServer> problemServers;

    @Schema(description = "时间窗内最近的请求记录，按时间倒序限量返回，非趋势视图为空列表")
    private List<RequestLogSummary> recentRequests;

    @Schema(description = "统计窗口环比对比：当前窗口与等长前一窗口的请求量/命中/失败计数与环比变化率，"
            + "仅趋势视图（管理端全局与工作区视图）返回，其余视图为 null")
    private TrendComparison trendComparison;
}
