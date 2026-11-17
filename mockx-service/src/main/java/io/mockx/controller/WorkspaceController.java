package io.mockx.controller;

import io.mockx.ApiResponse;
import io.mockx.enums.Permission;
import io.mockx.security.RequirePermission;
import io.mockx.dto.workspace.WorkspaceMemberView;
import io.mockx.dto.workspace.WorkspaceView;
import io.mockx.entity.WorkspaceEntity;
import io.mockx.service.WorkspaceService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/workspaces")
public class WorkspaceController {
    private final WorkspaceService workspaceService;

    public WorkspaceController(WorkspaceService workspaceService) {
        this.workspaceService = workspaceService;
    }

    @GetMapping
    public ApiResponse<List<WorkspaceView>> mine() {
        return ApiResponse.ok(workspaceService.mine());
    }

    @PostMapping
    @RequirePermission(Permission.WORKSPACE_CREATE)
    public ApiResponse<WorkspaceEntity> create(@RequestBody Map<String, String> body) {
        return ApiResponse.ok(workspaceService.create(body.get("name")));
    }

    @PostMapping("/{id}/members")
    @RequirePermission(Permission.WORKSPACE_MANAGE_MEMBERS)
    public ApiResponse<Void> addMember(@PathVariable Long id, @RequestBody Map<String, String> body) {
        workspaceService.addMember(id, body.get("username"), body.get("role"));
        return ApiResponse.ok();
    }

    @GetMapping("/{id}/members")
    @RequirePermission(Permission.WORKSPACE_MANAGE_MEMBERS)
    public ApiResponse<List<WorkspaceMemberView>> listMembers(@PathVariable Long id) {
        return ApiResponse.ok(workspaceService.listMembers(id));
    }

    @DeleteMapping("/{id}/members/{userId}")
    @RequirePermission(Permission.WORKSPACE_MANAGE_MEMBERS)
    public ApiResponse<Void> removeMember(@PathVariable Long id, @PathVariable Long userId) {
        workspaceService.removeMember(id, userId);
        return ApiResponse.ok();
    }

    @PutMapping("/{id}/members/{userId}")
    @RequirePermission(Permission.WORKSPACE_MANAGE_MEMBERS)
    public ApiResponse<Void> updateMemberRole(@PathVariable Long id, @PathVariable Long userId, @RequestBody Map<String, String> body) {
        workspaceService.updateMemberRole(id, userId, body.get("role"));
        return ApiResponse.ok();
    }

    @PutMapping("/{id}")
    @RequirePermission(Permission.WORKSPACE_RENAME)
    public ApiResponse<WorkspaceEntity> rename(@PathVariable Long id, @RequestBody Map<String, String> body) {
        return ApiResponse.ok(workspaceService.rename(id, body.get("name")));
    }

    @PostMapping("/{id}/transfer")
    @RequirePermission(Permission.WORKSPACE_TRANSFER)
    public ApiResponse<Void> transfer(@PathVariable Long id, @RequestBody Map<String, String> body) {
        workspaceService.transferOwnership(id, body.get("username"));
        return ApiResponse.ok();
    }

    @DeleteMapping("/{id}")
    @RequirePermission(Permission.WORKSPACE_DELETE)
    public ApiResponse<Void> delete(@PathVariable Long id) {
        workspaceService.delete(id);
        return ApiResponse.ok();
    }
}
