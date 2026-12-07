package io.mockx.service.controller;

import io.mockx.common.web.Result;
import io.mockx.service.request.dashboard.GetDashboardRequest;
import io.mockx.service.response.dashboard.GetDashboardResponse;
import io.mockx.service.service.DashboardService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.Valid;


@RestController
@Validated
@RequestMapping("/api")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @Operation(summary = "查询管理端全局总览统计")
    @GetMapping("/dashboard/admin")
    @PreAuthorize("hasAuthority('platform:dashboard:view_all')")
    public Result<GetDashboardResponse> getAdminDashboard(@Valid @ModelAttribute GetDashboardRequest request) {
        return Result.success(dashboardService.getAdminDashboard(request.getRangeHours()));
    }

    @Operation(summary = "查询指定工作区的总览统计")
    @GetMapping("/dashboard/me")
    @PreAuthorize("hasAuthority('platform:dashboard')")
    public Result<GetDashboardResponse> getMyDashboard(
            @RequestHeader(value = "X-Workspace-Id", required = false) Long workspaceId,
            @Valid @ModelAttribute GetDashboardRequest request) {
        return Result.success(dashboardService.getMyDashboard(workspaceId, request.getRangeHours()));
    }

    @Operation(summary = "查询指定服务器的总览统计")
    @GetMapping("/servers/{id}/dashboard")
    @PreAuthorize("hasAuthority('server:detail')")
    public Result<GetDashboardResponse> getServerDashboard(@PathVariable Long id) {
        return Result.success(dashboardService.getServerDashboard(id));
    }

    @Operation(summary = "查询指定端点的总览统计")
    @GetMapping("/endpoints/{id}/dashboard")
    @PreAuthorize("hasAuthority('endpoint:page')")
    public Result<GetDashboardResponse> getEndpointDashboard(@PathVariable Long id) {
        return Result.success(dashboardService.getEndpointDashboard(id));
    }
}
