package io.mockx.service.controller;

import io.mockx.service.entity.enums.AuditEventEnum;
import io.mockx.service.web.Audited;

import io.mockx.common.web.PageResp;
import io.mockx.common.web.Result;
import io.mockx.service.response.workspace.PageWorkspaceItem;
import io.mockx.service.response.workspace.PageWorkspaceMemberItem;

import io.mockx.service.request.workspace.AddWorkspaceMemberReq;
import io.mockx.service.request.workspace.CreateWorkspaceReq;
import io.mockx.service.response.workspace.CreateWorkspaceResp;
import io.mockx.service.request.workspace.RenameWorkspaceReq;
import io.mockx.service.request.workspace.TransferWorkspaceReq;
import io.mockx.service.request.workspace.UpdateWorkspaceMemberRoleReq;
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
    public Result<PageResp<PageWorkspaceItem>> pageMine() {
        return Result.success(workspaceService.pageMine());
    }

    @Operation(summary = "创建工作区")
    @Audited(AuditEventEnum.WORKSPACE_CREATE)
    @PostMapping
    public Result<CreateWorkspaceResp> create(@Valid @RequestBody CreateWorkspaceReq request) {
        return Result.success(workspaceService.create(request.getName()));
    }

    @Operation(summary = "为工作区添加成员并指定角色")
    @Audited(AuditEventEnum.WORKSPACE_MEMBER_INVITE)
    @PostMapping("/{id}/members")
    public Result<Void> addMember(@PathVariable Long id, @Valid @RequestBody AddWorkspaceMemberReq request) {
        workspaceService.addMember(id, request.getUsername(), request.getRole());
        return Result.success();
    }

    @Operation(summary = "查询工作区成员列表")
    @GetMapping("/{id}/members")
    public Result<PageResp<PageWorkspaceMemberItem>> pageMembers(@PathVariable Long id) {
        return Result.success(workspaceService.pageMembers(id));
    }

    @Operation(summary = "从工作区移除指定成员")
    @Audited(AuditEventEnum.WORKSPACE_MEMBER_REMOVE)
    @DeleteMapping("/{id}/members/{userId}")
    public Result<Void> removeMember(@PathVariable Long id, @PathVariable Long userId) {
        workspaceService.removeMember(id, userId);
        return Result.success();
    }

    @Operation(summary = "修改工作区成员的角色")
    @Audited(AuditEventEnum.WORKSPACE_MEMBER_ROLE)
    @PutMapping("/{id}/members/{userId}")
    public Result<Void> updateMemberRole(@PathVariable Long id, @PathVariable Long userId,
                                              @Valid @RequestBody UpdateWorkspaceMemberRoleReq request) {
        workspaceService.updateMemberRole(id, userId, request.getRole());
        return Result.success();
    }

    @Operation(summary = "重命名工作区")
    @Audited(AuditEventEnum.WORKSPACE_UPDATE)
    @PutMapping("/{id}")
    public Result<Void> rename(@PathVariable Long id, @Valid @RequestBody RenameWorkspaceReq request) {
        workspaceService.rename(id, request.getName());
        return Result.success();
    }

    @Operation(summary = "转让工作区所有权给指定用户")
    @Audited(AuditEventEnum.WORKSPACE_TRANSFER)
    @PostMapping("/{id}/transfer")
    public Result<Void> transfer(@PathVariable Long id, @Valid @RequestBody TransferWorkspaceReq request) {
        workspaceService.transferOwnership(id, request.getUsername());
        return Result.success();
    }

    @Operation(summary = "删除工作区及其下全部资源")
    @Audited(AuditEventEnum.WORKSPACE_DELETE)
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        workspaceService.delete(id);
        return Result.success();
    }
}
