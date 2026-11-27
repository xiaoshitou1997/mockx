package io.mockx.controller;

import io.mockx.common.web.ApiResponse;
import io.mockx.enums.Permission;
import io.mockx.security.RequirePermission;
import io.mockx.dto.dashboard.DashboardView;
import io.mockx.service.DashboardService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/dashboard/admin")
    @RequirePermission(Permission.DASHBOARD_ADMIN)
    public ApiResponse<DashboardView> admin(@RequestParam(defaultValue = "168") int rangeHours) {
        return ApiResponse.ok(dashboardService.admin(rangeHours));
    }

    @GetMapping("/dashboard/me")
    @RequirePermission(Permission.SERVER_LIST)
    public ApiResponse<DashboardView> mine(
            @RequestHeader(value = "X-Workspace-Id", required = false) Long workspaceId,
            @RequestParam(defaultValue = "168") int rangeHours) {
        return ApiResponse.ok(dashboardService.mine(workspaceId, rangeHours));
    }

    @GetMapping("/servers/{id}/dashboard")
    @RequirePermission(Permission.SERVER_VIEW)
    public ApiResponse<DashboardView> server(@PathVariable Long id) {
        return ApiResponse.ok(dashboardService.server(id));
    }

    @GetMapping("/endpoints/{id}/dashboard")
    @RequirePermission(Permission.SERVER_VIEW)
    public ApiResponse<DashboardView> endpoint(@PathVariable Long id) {
        return ApiResponse.ok(dashboardService.endpoint(id));
    }
}
