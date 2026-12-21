package io.mockx.service.controller;

import io.mockx.common.error.Asserts;
import io.mockx.common.error.CommonErrorCodeEnum;
import io.mockx.common.web.PageResp;
import io.mockx.common.web.Result;
import io.mockx.service.entity.enums.AdminRoleEnum;
import io.mockx.service.request.admin.AdminSaveAnnouncementReq;
import io.mockx.service.request.admin.AdminTransferWorkspaceReq;
import io.mockx.service.request.announcement.PageAnnouncementsReq;
import io.mockx.service.request.audit.PageAdminAuditLogsReq;
import io.mockx.service.response.admin.GetPlatformStatsResp;
import io.mockx.service.response.admin.GetPlatformTrendResp;
import io.mockx.service.response.announcement.AdminAnnouncementItem;
import io.mockx.service.response.announcement.CreateAnnouncementResp;
import io.mockx.service.response.audit.PageAuditLogItem;
import io.mockx.service.service.AnnouncementService;
import io.mockx.service.service.AdminWorkspaceService;
import io.mockx.service.service.AuditLogService;
import io.mockx.service.service.PlatformStatsService;
import io.mockx.service.service.security.SecurityUtils;
import io.mockx.service.service.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;


/**
 * M2 管理台功能端点（/admin-api）：平台仪表盘聚合、跨工作区审计检索、
 * 平台公告治理、工作区归属转移。守卫照 AdminUserController 私有断言模式：
 * 框架链 hasAnyAuthority(ROLE_SUPER/OPS/AUDITOR) 之外，控制器内角色断言双保险（AUDITOR 只读）。
 */
@RestController
@RequestMapping("/admin-api")
public class AdminM2Controller {

    private final PlatformStatsService platformStatsService;
    private final AuditLogService auditLogService;
    private final AnnouncementService announcementService;
    private final AdminWorkspaceService adminWorkspaceService;

    public AdminM2Controller(PlatformStatsService platformStatsService,
                             AuditLogService auditLogService,
                             AnnouncementService announcementService,
                             AdminWorkspaceService adminWorkspaceService) {
        this.platformStatsService = platformStatsService;
        this.auditLogService = auditLogService;
        this.announcementService = announcementService;
        this.adminWorkspaceService = adminWorkspaceService;
    }

    @Operation(summary = "平台仪表盘聚合统计（用户/工作区/服务/端点/今日请求/状态分布/配额汇总）")
    @GetMapping("/stats")
    public Result<GetPlatformStatsResp> stats() {
        requireAnyAdminRole();
        return Result.success(platformStatsService.stats());
    }

    @Operation(summary = "平台趋势（近 N 天逐日注册/请求/命中）")
    @GetMapping("/stats/trend")
    public Result<GetPlatformTrendResp> trend(@RequestParam(defaultValue = "30") int days) {
        return Result.success(platformStatsService.trend(days));
    }

    @Operation(summary = "跨工作区审计检索（按操作人/工作区/动作关键字/时间范围过滤）")
    @GetMapping("/audit-logs/page")
    public Result<PageResp<PageAuditLogItem>> auditLogs(@Valid PageAdminAuditLogsReq request) {
        requireAnyAdminRole();
        return Result.success(auditLogService.pageAdmin(request.getWorkspaceId(), request.getActorUsername(),
                request.getActionKeyword(), request.getFrom(), request.getTo(),
                request.safePageNumber(), request.safePageSize()));
    }

    @Operation(summary = "新建平台公告")
    @PostMapping("/announcements")
    public Result<CreateAnnouncementResp> createAnnouncement(@Valid @RequestBody AdminSaveAnnouncementReq request) {
        requireWriteRole();
        return Result.success(announcementService.create(request));
    }

    @Operation(summary = "更新平台公告（title/content/enabled 全量提交）")
    @PutMapping("/announcements/{id}")
    public Result<Void> updateAnnouncement(@PathVariable Long id,
                                           @Valid @RequestBody AdminSaveAnnouncementReq request) {
        requireWriteRole();
        announcementService.update(id, request);
        return Result.success(null);
    }

    @Operation(summary = "删除平台公告")
    @DeleteMapping("/announcements/{id}")
    public Result<Void> deleteAnnouncement(@PathVariable Long id) {
        requireWriteRole();
        announcementService.delete(id);
        return Result.success(null);
    }

    @Operation(summary = "分页检索平台公告（管理面）")
    @GetMapping("/announcements")
    public Result<PageResp<AdminAnnouncementItem>> announcements(@Valid PageAnnouncementsReq request) {
        requireAnyAdminRole();
        return Result.success(announcementService.page(request));
    }

    @Operation(summary = "工作区归属转移（目标用户须存在且 ENABLED）")
    @PutMapping("/workspaces/{id}/transfer")
    public Result<Void> transferWorkspace(@PathVariable Long id,
                                          @Valid @RequestBody AdminTransferWorkspaceReq request) {
        requireWriteRole();
        adminWorkspaceService.transfer(id, request.getTargetUserId());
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
}
