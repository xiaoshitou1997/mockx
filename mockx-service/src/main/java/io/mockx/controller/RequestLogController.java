package io.mockx.controller;

import io.mockx.common.web.ApiResponse;
import io.mockx.common.web.Page;
import io.mockx.dto.requestlog.RequestLogQuery;
import io.mockx.dto.requestlog.RequestLogSettingsView;
import io.mockx.dto.requestlog.RequestLogView;
import io.mockx.enums.Permission;
import io.mockx.enums.Protocol;
import io.mockx.protocol.log.RequestLogStatus;
import io.mockx.security.RequirePermission;
import io.mockx.service.RequestLogService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/api/request-logs")
public class RequestLogController {

    private final RequestLogService requestLogService;

    public RequestLogController(RequestLogService requestLogService) {
        this.requestLogService = requestLogService;
    }

    @GetMapping
    @RequirePermission(Permission.REQUEST_LOG_VIEW)
    public ApiResponse<Page<RequestLogView>> page(
            @RequestHeader(value = "X-Workspace-Id", required = false) Long workspaceId,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "20") long size,
            @RequestParam(required = false) Long serverId,
            @RequestParam(required = false) Long endpointId,
            @RequestParam(required = false) Protocol protocol,
            @RequestParam(required = false) RequestLogStatus status,
            @RequestParam(required = false) String traceId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to) {
        RequestLogQuery query = new RequestLogQuery();
        query.setPage(page);
        query.setSize(size);
        query.setServerId(serverId);
        query.setEndpointId(endpointId);
        query.setProtocol(protocol);
        query.setStatus(status);
        query.setTraceId(traceId);
        query.setKeyword(keyword);
        query.setFrom(from);
        query.setTo(to);
        return ApiResponse.ok(requestLogService.page(workspaceId, query));
    }

    @GetMapping("/{id}")
    @RequirePermission(Permission.REQUEST_LOG_VIEW)
    public ApiResponse<RequestLogView> get(
            @RequestHeader(value = "X-Workspace-Id", required = false) Long workspaceId,
            @PathVariable Long id) {
        return ApiResponse.ok(requestLogService.getInWorkspace(workspaceId, id));
    }

    @GetMapping("/settings")
    @RequirePermission(Permission.REQUEST_LOG_VIEW)
    public ApiResponse<RequestLogSettingsView> settings() {
        return ApiResponse.ok(requestLogService.settings());
    }
}
