package io.mockx.service.controller;

import io.mockx.service.entity.enums.AuditEventEnum;
import io.mockx.service.web.Audited;

import io.mockx.common.web.PageResp;
import io.mockx.common.web.Result;
import io.mockx.service.entity.WorkspaceEntity;
import io.mockx.service.entity.UserEntity;
import io.mockx.service.repository.UserRepository;
import io.mockx.service.repository.WorkspaceRepository;
import io.mockx.service.request.admin.AdminTransferWorkspaceReq;
import io.mockx.service.response.admin.AdminWorkspaceItem;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import io.mockx.service.repository.WorkspaceMemberRepository;
import io.mockx.service.repository.ServerRepository;
import io.mockx.service.response.workspace.PageWorkspaceMemberItem;
import io.mockx.service.service.AdminWorkspaceService;
import io.mockx.service.service.WorkspaceService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;


/**
 * 管理端工作区监管（/admin-api/workspaces）：全平台工作区总览 + 治理动作
 * （成员列表只读 / 归属转移 / 删除级联；2026-12-22 命名与职责归位——转移自 AdminM2Controller 归位同域）。
 */
@RestController
@RequestMapping("/admin-api/workspaces")
public class AdminWorkspaceController {

    private final WorkspaceRepository workspaceRepository;
    private final UserRepository userRepository;
    private final WorkspaceMemberRepository workspaceMemberRepository;
    private final ServerRepository serverRepository;
    private final WorkspaceService workspaceService;
    private final AdminWorkspaceService adminWorkspaceService;
    private final AdminRoleGuards adminRoleGuards;

    public AdminWorkspaceController(WorkspaceRepository workspaceRepository, UserRepository userRepository,
                                    WorkspaceMemberRepository workspaceMemberRepository, ServerRepository serverRepository,
                                    WorkspaceService workspaceService, AdminWorkspaceService adminWorkspaceService,
                                    AdminRoleGuards adminRoleGuards) {
        this.workspaceRepository = workspaceRepository;
        this.userRepository = userRepository;
        this.workspaceMemberRepository = workspaceMemberRepository;
        this.serverRepository = serverRepository;
        this.workspaceService = workspaceService;
        this.adminWorkspaceService = adminWorkspaceService;
        this.adminRoleGuards = adminRoleGuards;
    }

    @Operation(summary = "分页检索全平台工作区（只读监管）")
    @GetMapping("/page")
    public Result<PageResp<AdminWorkspaceItem>> page(@RequestParam(defaultValue = "1") int pageNumber,
                                                     @RequestParam(defaultValue = "20") int pageSize,
                                                     @RequestParam(required = false) String keyword) {
        Pageable pageable = PageRequest.of(Math.max(0, pageNumber - 1), Math.min(Math.max(1, pageSize), 100));
        Page<WorkspaceEntity> page = workspaceRepository.searchByKeyword(keyword == null ? "" : keyword, pageable);
        List<Long> ownerIds = page.getContent().stream().map(WorkspaceEntity::getUserId).distinct().toList();
        Map<Long, UserEntity> owners = ownerIds.isEmpty() ? Map.of()
                : userRepository.findByIdIn(ownerIds).stream()
                        .collect(Collectors.toMap(UserEntity::getId, Function.identity()));
        List<Long> workspaceIds = page.getContent().stream().map(WorkspaceEntity::getId).toList();
        Map<Long, Long> memberCounts = workspaceIds.isEmpty() ? Map.of()
                : toCountMap(workspaceMemberRepository.countByWorkspaceIds(workspaceIds));
        Map<Long, Long> serverCounts = workspaceIds.isEmpty() ? Map.of()
                : toCountMap(serverRepository.countByWorkspaceIds(workspaceIds));
        List<AdminWorkspaceItem> items = page.getContent().stream().map(w -> {
            UserEntity owner = owners.get(w.getUserId());
            return new AdminWorkspaceItem(w.getId(), w.getName(),
                    owner == null ? ("#" + w.getUserId()) : owner.getUsername(),
                    owner == null ? "" : owner.getName(), w.getCreatedAt(),
                    // 成员数含 OWNER：归属人不在 workspace_members 表，监管口径=有访问权的人数
                    memberCounts.getOrDefault(w.getId(), 0L) + 1,
                    serverCounts.getOrDefault(w.getId(), 0L));
        }).toList();
        PageResp<AdminWorkspaceItem> resp = new PageResp<>();
        resp.setPageNumber(page.getNumber() + 1);
        resp.setPageSize(page.getSize());
        resp.setTotal(page.getTotalElements());
        resp.setItems(items);
        return Result.success(resp);
    }

    @Operation(summary = "工作区成员列表（含 OWNER，监管只读）")
    @GetMapping("/{id}/members")
    public Result<PageResp<PageWorkspaceMemberItem>> members(@PathVariable Long id) {
        adminRoleGuards.requireAnyAdminRole();
        return Result.success(workspaceService.adminPageMembers(id));
    }

    @Operation(summary = "工作区归属转移（目标用户须存在且 ENABLED；仅 SUPER/OPS）")
    @Audited(AuditEventEnum.WORKSPACE_TRANSFER)
    @PutMapping("/{id}/transfer")
    public Result<Void> transferWorkspace(@PathVariable Long id,
                                          @Valid @RequestBody AdminTransferWorkspaceReq request) {
        adminRoleGuards.requireWriteRole();
        adminWorkspaceService.transfer(id, request.getTargetUserId());
        return Result.success(null);
    }

    @Operation(summary = "删除工作区（级联 servers→members→workspace；仅 SUPER/OPS）")
    @Audited(AuditEventEnum.WORKSPACE_DELETE)
    @DeleteMapping("/{id}")
    public Result<Void> deleteWorkspace(@PathVariable Long id) {
        adminRoleGuards.requireWriteRole();
        adminWorkspaceService.adminDelete(id);
        return Result.success(null);
    }

    /** 分组计数查询 → (workspaceId → count)。 */
    private static Map<Long, Long> toCountMap(List<Object[]> rows) {
        Map<Long, Long> map = new HashMap<>();
        for (Object[] row : rows) {
            map.put((Long) row[0], ((Number) row[1]).longValue());
        }
        return map;
    }
}
