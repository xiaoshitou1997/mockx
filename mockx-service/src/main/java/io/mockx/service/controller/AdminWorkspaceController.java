package io.mockx.service.controller;

import io.mockx.common.web.PageResp;
import io.mockx.common.web.Result;
import io.mockx.service.entity.WorkspaceEntity;
import io.mockx.service.entity.UserEntity;
import io.mockx.service.repository.UserRepository;
import io.mockx.service.repository.WorkspaceRepository;
import io.mockx.service.response.admin.AdminWorkspaceItem;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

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
import java.util.ArrayList;
import java.util.HashMap;
import io.mockx.common.error.Asserts;
import io.mockx.common.error.CommonErrorCodeEnum;
import io.mockx.service.entity.enums.AdminRoleEnum;
import io.mockx.service.service.security.SecurityUtils;
import io.mockx.service.service.security.UserPrincipal;


/**
 * 管理端工作区监管（/admin-api/workspaces）：全平台工作区总览 + 治理动作
 * （成员列表只读 / 删除级联，2026-12-19 深度缺口批；归属转移在 AdminM2Controller）。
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

    public AdminWorkspaceController(WorkspaceRepository workspaceRepository, UserRepository userRepository,
                                    WorkspaceMemberRepository workspaceMemberRepository, ServerRepository serverRepository,
                                    WorkspaceService workspaceService, AdminWorkspaceService adminWorkspaceService) {
        this.workspaceRepository = workspaceRepository;
        this.userRepository = userRepository;
        this.workspaceMemberRepository = workspaceMemberRepository;
        this.serverRepository = serverRepository;
        this.workspaceService = workspaceService;
        this.adminWorkspaceService = adminWorkspaceService;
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
        requireAnyAdminRole();
        return Result.success(workspaceService.adminPageMembers(id));
    }

    @Operation(summary = "删除工作区（级联 servers→members→workspace；仅 SUPER/OPS）")
    @DeleteMapping("/{id}")
    public Result<Void> deleteWorkspace(@PathVariable Long id) {
        requireWriteRole();
        adminWorkspaceService.adminDelete(id);
        return Result.success(null);
    }

    /** 管理端读面：SUPER/OPS/AUDITOR 皆可（链内已认证，角色断言双保险）。 */
    private void requireAnyAdminRole() {
        UserPrincipal principal = SecurityUtils.current();
        Asserts.notNull(principal, CommonErrorCodeEnum.COMMON_UNAUTHORIZED);
        try {
            AdminRoleEnum.valueOf(principal.getRole());
        } catch (IllegalArgumentException e) {
            throw Asserts.fail(CommonErrorCodeEnum.COMMON_FORBIDDEN);
        }
    }

    /** 管理端写面：仅 SUPER/OPS；AUDITOR 只读。 */
    private void requireWriteRole() {
        UserPrincipal principal = SecurityUtils.current();
        Asserts.notNull(principal, CommonErrorCodeEnum.COMMON_UNAUTHORIZED);
        AdminRoleEnum role;
        try {
            role = AdminRoleEnum.valueOf(principal.getRole());
        } catch (IllegalArgumentException e) {
            throw Asserts.fail(CommonErrorCodeEnum.COMMON_FORBIDDEN);
        }
        Asserts.isTrue(role == AdminRoleEnum.SUPER || role == AdminRoleEnum.OPS,
                CommonErrorCodeEnum.COMMON_FORBIDDEN);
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
