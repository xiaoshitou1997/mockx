package io.mockx.service.response.admin;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * 平台仪表盘聚合统计（管理台 /admin-api/stats，2026-12-22 V2 运营驾驶舱）：
 * 实体盘点 + 窗口口径请求指标（rangeHours 联动，含环比基准）+ 状态/协议分布。
 * 只聚合 count/sum，不查业务明细。
 */
@Schema(description = "平台仪表盘聚合统计响应")
public record GetPlatformStatsResp(
        @Schema(description = "用户总数（users 表，含特权账号）") long totalUsers,
        @Schema(description = "工作区总数（不含软删）") long totalWorkspaces,
        @Schema(description = "服务总数（不含软删）") long totalServers,
        @Schema(description = "端点总数（不含软删）") long totalEndpoints,
        @Schema(description = "场景总数（不含软删）") long totalScenes,
        @Schema(description = "统计窗口（小时，24/168/720）") int rangeHours,
        @Schema(description = "窗口内请求量") long rangeRequests,
        @Schema(description = "RUNNING 状态服务数") long runningServers,
        @Schema(description = "STOPPED 状态服务数") long stoppedServers,
        @Schema(description = "窗口内命中请求数（MATCHED）") long rangeHits,
        @Schema(description = "窗口内未命中与失败数") long rangeMissesAndErrors,
        @Schema(description = "窗口命中率（%）；窗口无请求为 null") Double hitRate,
        @Schema(description = "上一窗口请求量（环比基准）；上一窗口无数据为 null") Long prevRequests,
        @Schema(description = "请求量环比变化率（%）；无基准为 null") Double requestsChangeRate,
        @Schema(description = "上一窗口未命中与失败数") Long prevMissesAndErrors,
        @Schema(description = "未命中与失败环比变化率（%）；无基准为 null") Double missesChangeRate,
        @Schema(description = "窗口内请求状态分布（MATCHED/ENDPOINT_MISS/SCENE_MISS/ERROR）") List<StatusSlice> statusBreakdown,
        @Schema(description = "窗口内协议分布（按请求数降序）") List<ProtocolSlice> protocolBreakdown) {

    @Schema(description = "请求状态分布切片")
    public record StatusSlice(
            @Schema(description = "状态枚举名") String status,
            @Schema(description = "窗口内请求数") long count) {
    }

    @Schema(description = "协议分布切片")
    public record ProtocolSlice(
            @Schema(description = "协议名") String protocol,
            @Schema(description = "窗口内请求数") long count) {
    }
}
