package io.mockx.service.controller;

import io.mockx.common.web.Result;
import io.mockx.common.web.Page;
import io.mockx.service.request.requestlog.ListRequestLogsRequest;
import io.mockx.service.response.requestlog.GetRequestLogResponse;
import io.mockx.service.response.requestlog.GetRequestLogSettingsResponse;
import io.mockx.service.response.requestlog.ListRequestLogRow;
import io.mockx.service.service.RequestLogService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.Valid;


@RestController
@Validated
@RequestMapping("/api/request-logs")
public class RequestLogController {

    private final RequestLogService requestLogService;

    public RequestLogController(RequestLogService requestLogService) {
        this.requestLogService = requestLogService;
    }

    @Operation(summary = "分页查询工作区内的请求日志")
    @GetMapping
    @PreAuthorize("hasAuthority('request_log:list')")
    public Result<Page<ListRequestLogRow>> page(
            @RequestHeader(value = "X-Workspace-Id", required = false) Long workspaceId,
            @Valid @ModelAttribute ListRequestLogsRequest request) {
        return Result.success(requestLogService.page(workspaceId, request));
    }

    @Operation(summary = "按 ID 查询单条请求日志详情")
    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('request_log:list')")
    public Result<GetRequestLogResponse> get(
            @RequestHeader(value = "X-Workspace-Id", required = false) Long workspaceId,
            @PathVariable Long id) {
        return Result.success(new GetRequestLogResponse(requestLogService.getInWorkspace(workspaceId, id)));
    }

    @Operation(summary = "查询请求日志的保留时长与分页上限配置")
    @GetMapping("/settings")
    @PreAuthorize("hasAuthority('request_log:list')")
    public Result<GetRequestLogSettingsResponse> settings() {
        return Result.success(requestLogService.settings());
    }
}
