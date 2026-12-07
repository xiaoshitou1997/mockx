package io.mockx.service.response.dashboard;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.Instant;
import java.util.List;

import io.mockx.service.response.dashboard.ProblemServerResponse;
import io.mockx.service.response.dashboard.ProtocolBreakdownResponse;
import io.mockx.service.response.dashboard.ProtocolOverviewResponse;
import io.mockx.service.response.dashboard.RecentRequestResponse;
import io.mockx.service.response.dashboard.RequestStatusBreakdownResponse;
import io.mockx.service.response.dashboard.RequestTrendResponse;

@Schema(description = "总览统计响应，包含平台或工作区的资源计数、请求量指标与趋势分布")
@Data
@AllArgsConstructor
public class GetDashboardResponse {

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
    private ProtocolOverviewResponse protocolOverview;

    @Schema(description = "趋势统计的时间窗长度（小时），取值 24/168/720，超出取值范围的入参回退为 168；非趋势视图为 0")
    private int rangeHours;

    @Schema(description = "时间窗内按时间桶聚合的请求趋势，非趋势视图为空列表")
    private List<RequestTrendResponse> requestTrend;

    @Schema(description = "时间窗内按请求状态聚合的数量分布，非趋势视图为空列表")
    private List<RequestStatusBreakdownResponse> statusBreakdown;

    @Schema(description = "时间窗内按协议聚合的请求数量分布，按数量倒序，非趋势视图为空列表")
    private List<ProtocolBreakdownResponse> protocolBreakdown;

    @Schema(description = "时间窗内存在失败请求的问题服务器列表，按失败数倒序并限量返回，非趋势视图为空列表")
    private List<ProblemServerResponse> problemServers;

    @Schema(description = "时间窗内最近的请求记录，按时间倒序限量返回，非趋势视图为空列表")
    private List<RecentRequestResponse> recentRequests;
}
