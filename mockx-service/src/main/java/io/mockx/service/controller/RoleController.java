package io.mockx.service.controller;

import io.mockx.common.web.Result;
import io.mockx.common.web.Page;

import io.mockx.service.request.role.CreateRoleRequest;
import io.mockx.service.response.role.CreateRoleResponse;
import io.mockx.service.response.role.ListRolePermissionsResponse;
import io.mockx.service.request.role.RenameRoleRequest;
import io.mockx.service.response.role.RenameRoleResponse;
import io.mockx.service.response.role.ListRoleRow;
import io.mockx.service.request.role.UpdateRolePermissionsRequest;
import io.mockx.service.response.role.UpdateRolePermissionsResponse;
import io.mockx.service.service.RoleService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;

import jakarta.validation.Valid;



@RestController
@RequestMapping("/api/roles")
public class RoleController {

    private final RoleService roleService;

    public RoleController(RoleService roleService) {
        this.roleService = roleService;
    }

    @Operation(summary = "查询全部角色列表")
    @GetMapping
    @PreAuthorize("hasAuthority('role:list')")
    public Result<Page<ListRoleRow>> list() {
        var rows = roleService.list();
        return Result.success(new Page<>(rows, rows.size()));
    }

    @Operation(summary = "查询可分配给角色的权限点编码集合")
    @GetMapping("/permissions")
    @PreAuthorize("hasAuthority('role:list')")
    public Result<ListRolePermissionsResponse> permissions() {
        return Result.success(new ListRolePermissionsResponse(roleService.permissions()));
    }

    @Operation(summary = "全量覆盖指定角色的权限点")
    @PutMapping("/{id}/permissions")
    @PreAuthorize("hasAuthority('role:list:update')")
    public Result<UpdateRolePermissionsResponse> updatePermissions(@PathVariable Long id,
                                                           @Valid @RequestBody UpdateRolePermissionsRequest request) {
        return Result.success(new UpdateRolePermissionsResponse(roleService.updatePermissions(id, request)));
    }

    @Operation(summary = "创建角色并绑定权限点")
    @PostMapping
    @PreAuthorize("hasAuthority('role:list:create')")
    public Result<CreateRoleResponse> create(@Valid @RequestBody CreateRoleRequest request) {
        return Result.success(new CreateRoleResponse(roleService.create(request.getName(), request.getDescription(), request.getPermissions())));
    }

    @Operation(summary = "修改指定角色的名称与描述")
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('role:list:update')")
    public Result<RenameRoleResponse> rename(@PathVariable Long id, @Valid @RequestBody RenameRoleRequest request) {
        return Result.success(new RenameRoleResponse(roleService.rename(id, request.getName(), request.getDescription())));
    }

    @Operation(summary = "删除指定角色")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('role:list:delete')")
    public Result<Void> delete(@PathVariable Long id) {
        roleService.delete(id);
        return Result.success();
    }
}
