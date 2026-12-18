package io.mockx.service.response.admin;

import io.swagger.v3.oas.annotations.media.Schema;


/**
 * 平台仪表盘聚合统计（M2 管理台 /admin-api/stats）：只聚合 count/sum，不查业务明细。
 */
@Schema(description = "平台仪表盘聚合统计响应")
public record GetPlatformStatsResp(
        @Schema(description = "用户总数（users 表，含特权账号）") long totalUsers,
        @Schema(description = "工作区总数（不含软删）") long totalWorkspaces,
        @Schema(description = "服务总数（不含软删）") long totalServers,
        @Schema(description = "端点总数（不含软删）") long totalEndpoints,
        @Schema(description = "今日请求量（request_logs 本地时区当日零点起 count）") long todayRequests,
        @Schema(description = "RUNNING 状态服务数") long runningServers,
        @Schema(description = "STOPPED 状态服务数") long stoppedServers,
        @Schema(description = "用户服务器配额汇总（sum quota_server，未配置计 0）") long quotaServerSum,
        @Schema(description = "用户端点配额汇总（sum quota_endpoint，未配置计 0）") long quotaEndpointSum,
        @Schema(description = "用户每秒请求配额汇总（sum quota_rps，未配置计 0）") long quotaRpsSum) {
}
