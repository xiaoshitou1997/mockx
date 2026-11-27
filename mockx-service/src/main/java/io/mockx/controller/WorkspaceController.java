package io.mockx.controller;

import io.mockx.common.web.Page;

import io.mockx.common.web.ApiResponse;
import io.mockx.dto.workspace.AddWorkspaceMemberRequest;
import io.mockx.dto.workspace.CreateWorkspaceRequest;
import io.mockx.dto.workspace.RenameWorkspaceRequest;
import io.mockx.dto.workspace.TransferWorkspaceRequest;
import io.mockx.dto.workspace.UpdateWorkspaceMemberRoleRequest;
import io.mockx.dto.workspace.WorkspaceMemberView;
import io.mockx.dto.workspace.WorkspaceView;
import io.mockx.enums.Permission;
import io.mockx.security.RequirePermission;
import io.mockx.service.WorkspaceService;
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
@RequestMapping("/api/workspaces")
public class WorkspaceController {
    private final WorkspaceService workspaceService;

    public WorkspaceController(WorkspaceService workspaceService) {
        this.workspaceService = workspaceService;
    }

    @GetMapping
    public ApiResponse<Page<WorkspaceView>> mine() {
        // 子资源全量列表包固定分页结构（rows 全量、total=rows.size()，规模受业务约束，分页豁免见 HLD）
        var rows = workspaceService.mine();
        return ApiResponse.ok(new Page<>(rows, rows.size()));
    }

    @PostMapping
    @RequirePermission(Permission.WORKSPACE_CREATE)
    public ApiResponse<WorkspaceView> create(@Valid @RequestBody CreateWorkspaceRequest request) {
        return ApiResponse.ok(workspaceService.create(request.getName()));
    }

    @PostMapping("/{id}/members")
    @RequirePermission(Permission.WORKSPACE_MANAGE_MEMBERS)
    public ApiResponse<Void> addMember(@PathVariable Long id, @Valid @RequestBody AddWorkspaceMemberRequest request) {
        workspaceService.addMember(id, request.getUsername(), request.getRole());
        return ApiResponse.ok();
    }

    @GetMapping("/{id}/members")
    @RequirePermission(Permission.WORKSPACE_MANAGE_MEMBERS)
    public ApiResponse<Page<WorkspaceMemberView>> listMembers(@PathVariable Long id) {
        // 子资源全量列表包固定分页结构（rows 全量、total=rows.size()，规模受业务约束，分页豁免见 HLD）
        var rows = workspaceService.listMembers(id);
        return ApiResponse.ok(new Page<>(rows, rows.size()));
    }

    @DeleteMapping("/{id}/members/{userId}")
    @RequirePermission(Permission.WORKSPACE_MANAGE_MEMBERS)
    public ApiResponse<Void> removeMember(@PathVariable Long id, @PathVariable Long userId) {
        workspaceService.removeMember(id, userId);
        return ApiResponse.ok();
    }

    @PutMapping("/{id}/members/{userId}")
    @RequirePermission(Permission.WORKSPACE_MANAGE_MEMBERS)
    public ApiResponse<Void> updateMemberRole(@PathVariable Long id, @PathVariable Long userId,
                                              @Valid @RequestBody UpdateWorkspaceMemberRoleRequest request) {
        workspaceService.updateMemberRole(id, userId, request.getRole());
        return ApiResponse.ok();
    }

    @PutMapping("/{id}")
    @RequirePermission(Permission.WORKSPACE_RENAME)
    public ApiResponse<WorkspaceView> rename(@PathVariable Long id, @Valid @RequestBody RenameWorkspaceRequest request) {
        return ApiResponse.ok(workspaceService.rename(id, request.getName()));
    }

    @PostMapping("/{id}/transfer")
    @RequirePermission(Permission.WORKSPACE_TRANSFER)
    public ApiResponse<Void> transfer(@PathVariable Long id, @Valid @RequestBody TransferWorkspaceRequest request) {
        workspaceService.transferOwnership(id, request.getUsername());
        return ApiResponse.ok();
    }

    @DeleteMapping("/{id}")
    @RequirePermission(Permission.WORKSPACE_DELETE)
    public ApiResponse<Void> delete(@PathVariable Long id) {
        workspaceService.delete(id);
        return ApiResponse.ok();
    }
}
