package io.mockx.controller;

import io.mockx.common.web.ApiResponse;
import io.mockx.common.web.Page;
import io.mockx.dto.audit.AuditLogView;
import io.mockx.enums.AuditAction;
import io.mockx.enums.AuditResourceType;
import io.mockx.enums.Permission;
import io.mockx.security.RequirePermission;
import io.mockx.service.AuditLogService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/audit-logs")
public class AuditLogController {

    private final AuditLogService auditLogService;

    public AuditLogController(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    @GetMapping
    @RequirePermission(Permission.AUDIT_VIEW)
    public ApiResponse<Page<AuditLogView>> page(
            @RequestHeader(value = "X-Workspace-Id", required = false) Long workspaceId,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "20") long size,
            @RequestParam(required = false) AuditAction action,
            @RequestParam(required = false) AuditResourceType resourceType,
            @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(auditLogService.page(workspaceId, page, size, action, resourceType, keyword));
    }
}
