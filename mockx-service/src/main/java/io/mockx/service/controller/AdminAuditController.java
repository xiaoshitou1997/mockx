package io.mockx.service.controller;

import io.mockx.common.error.Asserts;
import io.mockx.common.web.PageResp;
import io.mockx.common.web.Result;
import io.mockx.service.request.audit.PageAdminAuditLogsReq;
import io.mockx.service.response.audit.PageAuditLogItem;
import io.mockx.service.service.AuditLogService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台审计检索（/admin-api/audit-logs）：跨工作区治理检索（UI-DESIGN V1.0 裁决——审计查询
 * 收归管理端唯一治理入口）。原 AdminM2Controller 按域归位。
 */
@RestController
@RequestMapping("/admin-api/audit-logs")
public class AdminAuditController {

    private final AuditLogService auditLogService;
    private final AdminRoleGuards adminRoleGuards;

    public AdminAuditController(AuditLogService auditLogService, AdminRoleGuards adminRoleGuards) {
        this.auditLogService = auditLogService;
        this.adminRoleGuards = adminRoleGuards;
    }

    @Operation(summary = "跨工作区审计检索（按操作人/工作区/动作关键字/时间范围过滤）")
    @GetMapping("/page")
    public Result<PageResp<PageAuditLogItem>> auditLogs(@Valid PageAdminAuditLogsReq request) {
        adminRoleGuards.requireAnyAdminRole();
        return Result.success(auditLogService.pageAdmin(request.getWorkspaceId(), request.getActorUsername(),
                request.getActionKeyword(), request.getFrom(), request.getTo(),
                request.safePageNumber(), request.safePageSize()));
    }
}
