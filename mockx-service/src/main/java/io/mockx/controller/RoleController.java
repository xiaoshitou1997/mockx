package io.mockx.controller;

import io.mockx.common.web.Page;

import io.mockx.common.web.ApiResponse;
import io.mockx.dto.role.CreateRoleRequest;
import io.mockx.dto.role.RenameRoleRequest;
import io.mockx.dto.role.RoleView;
import io.mockx.dto.role.UpdateRolePermissionsRequest;
import io.mockx.enums.Permission;
import io.mockx.security.RequirePermission;
import io.mockx.service.RoleService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

import java.util.List;

@RestController
@RequestMapping("/api/roles")
public class RoleController {

    private final RoleService roleService;

    public RoleController(RoleService roleService) {
        this.roleService = roleService;
    }

    @GetMapping
    @RequirePermission(Permission.ROLE_VIEW)
    public ApiResponse<Page<RoleView>> list() {
        // 子资源全量列表包固定分页结构（rows 全量、total=rows.size()，规模受业务约束，分页豁免见 HLD）
        var rows = roleService.list();
        return ApiResponse.ok(new Page<>(rows, rows.size()));
    }

    @GetMapping("/permissions")
    @RequirePermission(Permission.ROLE_VIEW)
    public ApiResponse<List<String>> permissions() {
        return ApiResponse.ok(roleService.permissions());
    }

    @PutMapping("/{id}/permissions")
    @RequirePermission(Permission.ROLE_UPDATE)
    public ApiResponse<RoleView> updatePermissions(@PathVariable Long id,
                                                    @Valid @RequestBody UpdateRolePermissionsRequest request) {
        return ApiResponse.ok(roleService.updatePermissions(id, request));
    }

    @PostMapping
    @RequirePermission(Permission.ROLE_UPDATE)
    public ApiResponse<RoleView> create(@Valid @RequestBody CreateRoleRequest request) {
        return ApiResponse.ok(roleService.create(request.getName(), request.getDescription(), request.getPermissions()));
    }

    @PutMapping("/{id}")
    @RequirePermission(Permission.ROLE_UPDATE)
    public ApiResponse<RoleView> rename(@PathVariable Long id, @Valid @RequestBody RenameRoleRequest request) {
        return ApiResponse.ok(roleService.rename(id, request.getName(), request.getDescription()));
    }

    @DeleteMapping("/{id}")
    @RequirePermission(Permission.ROLE_UPDATE)
    public ApiResponse<Void> delete(@PathVariable Long id) {
        roleService.delete(id);
        return ApiResponse.ok(null);
    }
}
