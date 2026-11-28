package io.mockx.controller;

import io.mockx.common.web.ApiResponse;
import io.mockx.enums.Permission;
import io.mockx.security.RequirePermission;
import io.mockx.dto.server.ManagementOverviewView;
import io.mockx.dto.server.RecordAllResultView;
import io.mockx.dto.server.ServerExportView;
import io.mockx.common.web.Page;
import io.mockx.dto.server.ConnectionInfo;
import io.mockx.dto.server.CreateServerRequest;
import io.mockx.dto.server.ServerView;
import io.mockx.dto.server.ServerHealthView;
import io.mockx.dto.server.UpdateServerRequest;
import io.mockx.dto.requestlog.VerificationResult;
import io.mockx.dto.requestlog.VerifyRequest;
import io.mockx.dto.requestlog.RecordedStub;
import io.mockx.dto.requestlog.RequestLogView;
import io.mockx.service.ManagementService;
import io.mockx.service.RequestLogService;
import io.mockx.service.RequestRecordingService;
import io.mockx.service.RequestVerificationService;
import io.mockx.service.ServerService;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/servers")
public class ServerController {

    private final ServerService serverService;
    private final ManagementService managementService;
    private final RequestVerificationService requestVerificationService;
    private final RequestRecordingService requestRecordingService;
    private final RequestLogService requestLogService;

    public ServerController(ServerService serverService, ManagementService managementService,
                            RequestVerificationService requestVerificationService,
                            RequestRecordingService requestRecordingService,
                            RequestLogService requestLogService) {
        this.serverService = serverService;
        this.managementService = managementService;
        this.requestVerificationService = requestVerificationService;
        this.requestRecordingService = requestRecordingService;
        this.requestLogService = requestLogService;
    }

    @PostMapping
    @RequirePermission(Permission.SERVER_CREATE)
    public ApiResponse<ServerView> create(@RequestHeader(value = "X-Workspace-Id", required = false) Long workspaceId, @Valid @RequestBody CreateServerRequest request) {
        return ApiResponse.ok(serverService.create(workspaceId, request));
    }

    @PutMapping("/{id}")
    @RequirePermission(Permission.SERVER_UPDATE)
    public ApiResponse<ServerView> update(@PathVariable Long id, @Valid @RequestBody UpdateServerRequest request) {
        return ApiResponse.ok(serverService.update(id, request));
    }

    @PostMapping("/{id}/start")
    @RequirePermission(Permission.SERVER_START_STOP)
    public ApiResponse<Void> start(@PathVariable Long id) {
        serverService.start(id);
        return ApiResponse.ok();
    }

    @PostMapping("/{id}/stop")
    @RequirePermission(Permission.SERVER_START_STOP)
    public ApiResponse<Void> stop(@PathVariable Long id) {
        serverService.stop(id);
        return ApiResponse.ok();
    }

    @PostMapping("/{id}/restart")
    @RequirePermission(Permission.SERVER_START_STOP)
    public ApiResponse<Void> restart(@PathVariable Long id) {
        serverService.restart(id);
        return ApiResponse.ok();
    }

    @DeleteMapping("/{id}")
    @RequirePermission(Permission.SERVER_DELETE)
    public ApiResponse<Void> delete(@PathVariable Long id) {
        serverService.delete(id);
        return ApiResponse.ok();
    }

    @GetMapping("/{id}")
    @RequirePermission(Permission.SERVER_VIEW)
    public ApiResponse<ServerView> get(@PathVariable Long id) {
        return ApiResponse.ok(serverService.get(id));
    }

    @GetMapping("/{id}/connection")
    @RequirePermission(Permission.SERVER_VIEW)
    public ApiResponse<ConnectionInfo> connection(@PathVariable Long id) {
        return ApiResponse.ok(serverService.connectionInfo(id));
    }

    @GetMapping("/{id}/health")
    @RequirePermission(Permission.SERVER_VIEW)
    public ApiResponse<ServerHealthView> health(@PathVariable Long id) {
        return ApiResponse.ok(serverService.health(id));
    }

    @GetMapping("/{id}/management")
    @RequirePermission(Permission.SERVER_VIEW)
    public ApiResponse<ManagementOverviewView> management(@PathVariable Long id,
                                                                              @RequestParam(defaultValue = "20") int logLimit) {
        return ApiResponse.ok(managementService.overview(id, logLimit));
    }

    @PostMapping("/{id}/requests/verify")
    @RequirePermission(Permission.REQUEST_LOG_VIEW)
    public ApiResponse<VerificationResult> verifyRequests(@PathVariable Long id,
                                                          @Valid @RequestBody VerifyRequest request) {
        return ApiResponse.ok(requestVerificationService.verify(id, request));
    }

    @PostMapping("/{id}/requests/{logId}/record")
    @RequirePermission(Permission.SCENE_MANAGE)
    public ApiResponse<RecordedStub> recordRequest(@PathVariable Long id, @PathVariable Long logId) {
        return ApiResponse.ok(requestRecordingService.record(id, logId));
    }

    @PostMapping("/{id}/requests/record-all")
    @RequirePermission(Permission.SCENE_MANAGE)
    public ApiResponse<RecordAllResultView> recordAll(
            @PathVariable Long id,
            @RequestParam(defaultValue = "50") int maxScenes) {
        int created = requestRecordingService.recordAll(id, maxScenes);
        return ApiResponse.ok(new RecordAllResultView(created));
    }

    @GetMapping
    @RequirePermission(Permission.SERVER_LIST)
    public ApiResponse<Page<ServerView>> page(
            @RequestHeader(value = "X-Workspace-Id", required = false) Long workspaceId,
            @RequestParam(defaultValue = "1") @Min(value = 1, message = "{validation.page.page.min}") long page,
            @RequestParam(defaultValue = "10") @Min(value = 1, message = "{validation.page.size.min}") @Max(value = 100, message = "{validation.page.size.max}") long size,
            @RequestParam(required = false) String protocol,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String environment,
            @RequestParam(required = false) String tag,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "createdAt") String sort,
            @RequestParam(defaultValue = "desc") String direction) {
        return ApiResponse.ok(serverService.page(workspaceId, page, size, protocol, status,
                environment, tag, keyword, sort, direction));
    }

    @GetMapping("/{id}/requests")
    @RequirePermission(Permission.REQUEST_LOG_VIEW)
    public ApiResponse<Page<RequestLogView>> requestLogs(
            @PathVariable Long id,
            @RequestParam(defaultValue = "1") @Min(value = 1, message = "{validation.page.page.min}") long page,
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "{validation.page.size.min}") @Max(value = 100, message = "{validation.page.size.max}") long size,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long endpointId) {
        return ApiResponse.ok(requestLogService.pageByServer(id, page, size, status, endpointId));
    }

    @GetMapping("/{id}/requests/{logId}")
    @RequirePermission(Permission.REQUEST_LOG_VIEW)
    public ApiResponse<RequestLogView> requestLogDetail(@PathVariable Long id, @PathVariable Long logId) {
        RequestLogView view = requestLogService.getForServer(id, logId);
        return ApiResponse.ok(view);
    }

    @PostMapping("/{id}/clone")
    @RequirePermission(Permission.SERVER_CLONE)
    public ApiResponse<ServerView> clone(@PathVariable Long id,
                                         @RequestParam(required = false) String name) {
        return ApiResponse.ok(serverService.clone(id, name));
    }

    @GetMapping("/{id}/export")
    @RequirePermission(Permission.SERVER_EXPORT)
    public ApiResponse<ServerExportView> exportConfig(@PathVariable Long id) {
        return ApiResponse.ok(serverService.exportConfig(id));
    }

    @PostMapping("/import")
    @RequirePermission(Permission.SERVER_IMPORT)
    public ApiResponse<ServerView> importConfig(
            @RequestHeader(value = "X-Workspace-Id", required = false) Long workspaceId,
            @Valid @RequestBody ServerExportView config) {
        return ApiResponse.ok(serverService.importConfig(workspaceId, config));
    }
}
