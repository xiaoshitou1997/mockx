package io.mockx.service.controller;
import jakarta.validation.Valid;

import io.mockx.common.web.Result;
import io.mockx.common.web.Page;
import io.mockx.service.response.audit.PageAuditLogResponseItem;
import io.mockx.service.service.AuditLogService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import io.mockx.service.request.audit.PageAuditLogsRequest;
import org.springframework.web.bind.annotation.ModelAttribute;


@RestController
@Validated
@RequestMapping("/api/audit-logs")
public class AuditLogController {

    private final AuditLogService auditLogService;

    public AuditLogController(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    @Operation(summary = "分页查询操作审计日志")
    @GetMapping
    @PreAuthorize("hasAuthority('audit:list')")
    public Result<Page<PageAuditLogResponseItem>> page(
            @RequestHeader(value = "X-Workspace-Id", required = false) Long workspaceId,
            @Valid @ModelAttribute PageAuditLogsRequest request) {
        return Result.success(auditLogService.page(workspaceId, request.safePageNumber(), request.safePageSize(), request.getAction(),
                request.getResourceType(), request.getKeyword()));
    }
}
