package io.mockx.service.controller;

import io.mockx.common.web.Result;
import io.mockx.service.response.admin.GetPlatformStatsResp;
import io.mockx.service.response.admin.GetPlatformTrendResp;
import io.mockx.service.service.PlatformStatsService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台统计（/admin-api/stats）：管理台仪表盘聚合指标与趋势。原 AdminM2Controller 按域归位
 * （2026-12-22：批次代号不进类名，统计归统计域）。
 */
@RestController
@RequestMapping("/admin-api")
public class AdminStatsController {

    private final PlatformStatsService platformStatsService;
    private final AdminRoleGuards adminRoleGuards;

    public AdminStatsController(PlatformStatsService platformStatsService, AdminRoleGuards adminRoleGuards) {
        this.platformStatsService = platformStatsService;
        this.adminRoleGuards = adminRoleGuards;
    }

    @Operation(summary = "平台仪表盘聚合统计（实体盘点+窗口口径请求指标+状态/协议分布，rangeHours 联动）")
    @GetMapping("/stats")
    public Result<GetPlatformStatsResp> stats(@RequestParam(defaultValue = "168") int rangeHours) {
        adminRoleGuards.requireAnyAdminRole();
        return Result.success(platformStatsService.stats(rangeHours));
    }

    @Operation(summary = "平台趋势（近 N 天逐日注册/请求/命中）")
    @GetMapping("/stats/trend")
    public Result<GetPlatformTrendResp> trend(@RequestParam(defaultValue = "30") int days) {
        adminRoleGuards.requireAnyAdminRole();
        return Result.success(platformStatsService.trend(days));
    }
}
