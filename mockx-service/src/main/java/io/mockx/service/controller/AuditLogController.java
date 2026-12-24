package io.mockx.service.controller;
import jakarta.validation.Valid;

import io.mockx.common.web.Result;
import io.mockx.common.web.PageResp;
import io.mockx.service.response.audit.AuditLogDetailResp;
import io.mockx.service.response.audit.PageAuditLogItem;
import io.mockx.service.service.AuditLogService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.validation.annotation.Validated;
import io.mockx.service.request.audit.PageAuditLogsReq;
import org.springframework.web.bind.annotation.ModelAttribute;

@RestController
@Validated
@RequestMapping("/api/audit-logs")
public class AuditLogController {

    private final AuditLogService auditLogService;

    public AuditLogController(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    /** 用户面审计=我的操作（actor 界定，无工作区维度，V35 结构终稿）。 */
    @Operation(summary = "分页查询我的操作审计")
    @GetMapping
    public Result<PageResp<PageAuditLogItem>> page(@Valid @ModelAttribute PageAuditLogsReq request) {
        return Result.success(auditLogService.page(request.safePageNumber(), request.safePageSize(),
                request.getEventKeyword(), request.getKeyword(), request.getFrom(), request.getTo()));
    }

    /** 审计详情（V35）：输入/输出载荷只随详情下发，列表保持轻。非本人行一律不可见。 */
    @Operation(summary = "操作审计详情（含请求/响应载荷）")
    @GetMapping("/{id}")
    public Result<AuditLogDetailResp> detail(@PathVariable Long id) {
        return Result.success(auditLogService.detail(id));
    }
}
