package io.mockx.service.controller;

import io.mockx.common.web.Result;
import io.mockx.common.web.Page;

import io.mockx.service.request.workspace.AddWorkspaceMemberRequest;
import io.mockx.service.request.workspace.CreateWorkspaceRequest;
import io.mockx.service.response.workspace.CreateWorkspaceResponse;
import io.mockx.service.request.workspace.RenameWorkspaceRequest;
import io.mockx.service.response.workspace.RenameWorkspaceResponse;
import io.mockx.service.request.workspace.TransferWorkspaceRequest;
import io.mockx.service.request.workspace.UpdateWorkspaceMemberRoleRequest;
import io.mockx.service.response.workspace.ListWorkspaceMemberRow;
import io.mockx.service.response.workspace.ListWorkspaceRow;
import io.mockx.service.service.WorkspaceService;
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
@RequestMapping("/api/workspaces")
public class WorkspaceController {
    private final WorkspaceService workspaceService;

    public WorkspaceController(WorkspaceService workspaceService) {
        this.workspaceService = workspaceService;
    }

    @Operation(summary = "查询当前用户可访问的工作区列表")
    @GetMapping
    public Result<Page<ListWorkspaceRow>> mine() {
        var rows = workspaceService.mine();
        return Result.success(new Page<>(rows, rows.size()));
    }

    @Operation(summary = "创建工作区")
    @PostMapping
    @PreAuthorize("hasAuthority('workspace:page:create')")
    public Result<CreateWorkspaceResponse> create(@Valid @RequestBody CreateWorkspaceRequest request) {
        return Result.success(new CreateWorkspaceResponse(workspaceService.create(request.getName())));
    }

    @Operation(summary = "为工作区添加成员并指定角色")
    @PostMapping("/{id}/members")
    @PreAuthorize("hasAuthority('workspace:page:manage_members')")
    public Result<Void> addMember(@PathVariable Long id, @Valid @RequestBody AddWorkspaceMemberRequest request) {
        workspaceService.addMember(id, request.getUsername(), request.getRole());
        return Result.success();
    }

    @Operation(summary = "查询工作区成员列表")
    @GetMapping("/{id}/members")
    @PreAuthorize("hasAuthority('workspace:page')")
    public Result<Page<ListWorkspaceMemberRow>> listMembers(@PathVariable Long id) {
        var rows = workspaceService.listMembers(id);
        return Result.success(new Page<>(rows, rows.size()));
    }

    @Operation(summary = "从工作区移除指定成员")
    @DeleteMapping("/{id}/members/{userId}")
    @PreAuthorize("hasAuthority('workspace:page:manage_members')")
    public Result<Void> removeMember(@PathVariable Long id, @PathVariable Long userId) {
        workspaceService.removeMember(id, userId);
        return Result.success();
    }

    @Operation(summary = "修改工作区成员的角色")
    @PutMapping("/{id}/members/{userId}")
    @PreAuthorize("hasAuthority('workspace:page:manage_members')")
    public Result<Void> updateMemberRole(@PathVariable Long id, @PathVariable Long userId,
                                              @Valid @RequestBody UpdateWorkspaceMemberRoleRequest request) {
        workspaceService.updateMemberRole(id, userId, request.getRole());
        return Result.success();
    }

    @Operation(summary = "重命名工作区")
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('workspace:page:rename')")
    public Result<RenameWorkspaceResponse> rename(@PathVariable Long id, @Valid @RequestBody RenameWorkspaceRequest request) {
        return Result.success(new RenameWorkspaceResponse(workspaceService.rename(id, request.getName())));
    }

    @Operation(summary = "转让工作区所有权给指定用户")
    @PostMapping("/{id}/transfer")
    @PreAuthorize("hasAuthority('workspace:page:transfer')")
    public Result<Void> transfer(@PathVariable Long id, @Valid @RequestBody TransferWorkspaceRequest request) {
        workspaceService.transferOwnership(id, request.getUsername());
        return Result.success();
    }

    @Operation(summary = "删除工作区及其下全部资源")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('workspace:page:delete')")
    public Result<Void> delete(@PathVariable Long id) {
        workspaceService.delete(id);
        return Result.success();
    }
}
