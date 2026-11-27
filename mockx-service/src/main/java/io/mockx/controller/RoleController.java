package io.mockx.controller;

import io.mockx.ApiResponse;
import io.mockx.dto.role.RoleView;
import io.mockx.dto.role.UpdateRolePermissionsRequest;
import io.mockx.enums.Permission;
import io.mockx.security.RequirePermission;
import io.mockx.service.RoleService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import java.util.Map;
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
    public ApiResponse<List<RoleView>> list() {
        return ApiResponse.ok(roleService.list());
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
    public ApiResponse<RoleView> create(@RequestBody Map<String, Object> body) {
        @SuppressWarnings("unchecked")
        List<String> permissions = (List<String>) body.get("permissions");
        return ApiResponse.ok(roleService.create(
                (String) body.get("name"),
                (String) body.get("description"),
                permissions));
    }

    @PutMapping("/{id}")
    @RequirePermission(Permission.ROLE_UPDATE)
    public ApiResponse<RoleView> rename(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        return ApiResponse.ok(roleService.rename(id,
                (String) body.get("name"),
                (String) body.get("description")));
    }

    @DeleteMapping("/{id}")
    @RequirePermission(Permission.ROLE_UPDATE)
    public ApiResponse<Void> delete(@PathVariable Long id) {
        roleService.delete(id);
        return ApiResponse.ok(null);
    }
}
