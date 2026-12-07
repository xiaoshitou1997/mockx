package io.mockx.service.controller;

import io.mockx.common.web.Result;
import io.mockx.service.response.permission.GetPermissionTreeResponse;
import io.mockx.service.response.permission.ListNavigationResponse;
import io.mockx.service.service.PermissionTreeService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;


@RestController
@RequestMapping("/api/permissions")
public class PermissionController {

    private final PermissionTreeService permissionTreeService;

    public PermissionController(PermissionTreeService permissionTreeService) {
        this.permissionTreeService = permissionTreeService;
    }

    @Operation(summary = "查询完整权限点树")
    @GetMapping("/tree")
    @PreAuthorize("hasAuthority('role:list')")
    public Result<GetPermissionTreeResponse> tree() {
        return Result.success(permissionTreeService.tree());
    }

    @Operation(summary = "查询当前用户可见的导航入口")
    @GetMapping("/navigation")
    public Result<ListNavigationResponse> navigation() {
        return Result.success(new ListNavigationResponse(permissionTreeService.navigation()));
    }
}
