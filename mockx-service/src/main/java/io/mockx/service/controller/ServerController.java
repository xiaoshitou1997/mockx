package io.mockx.service.controller;

import io.mockx.common.web.Result;
import io.mockx.service.response.server.GetServerManagementResponse;
import io.mockx.service.request.server.GetServerManagementRequest;
import io.mockx.service.request.server.CloneServerRequest;
import io.mockx.service.response.server.CloneServerResponse;
import io.mockx.service.response.server.CreateServerResponse;
import io.mockx.service.request.server.ImportServerRequest;
import io.mockx.service.response.server.ImportServerResponse;
import io.mockx.service.request.server.RecordAllRequestsRequest;
import io.mockx.service.response.server.RecordAllRequestsResponse;
import io.mockx.service.response.server.ExportServerResponse;
import io.mockx.common.web.Page;
import io.mockx.service.response.server.GetServerConnectionResponse;
import io.mockx.service.request.server.CreateServerRequest;
import io.mockx.service.response.server.GetServerResponse;
import io.mockx.service.response.server.ListServerRow;
import io.mockx.service.response.server.GetServerHealthResponse;
import io.mockx.service.request.server.UpdateServerRequest;
import io.mockx.service.response.server.UpdateServerResponse;
import io.mockx.service.response.requestlog.VerifyServerRequestsResponse;
import io.mockx.service.request.requestlog.VerifyServerRequestsRequest;
import io.mockx.service.response.requestlog.GetRequestLogResponse;
import io.mockx.service.response.requestlog.RecordRequestResponse;
import io.mockx.service.request.requestlog.ListServerRequestLogsRequest;
import io.mockx.service.response.requestlog.ListRequestLogRow;
import io.mockx.service.service.ManagementService;
import io.mockx.service.service.RequestLogPageQuery;
import io.mockx.service.service.RequestLogService;
import io.mockx.service.service.RequestRecordingService;
import io.mockx.service.service.RequestVerificationService;
import io.mockx.service.service.ServerService;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;
import io.mockx.service.request.server.ListServersRequest;
import io.mockx.service.service.ServerPageQuery;
import org.springframework.web.bind.annotation.ModelAttribute;
import io.swagger.v3.oas.annotations.Operation;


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

    @Operation(summary = "创建 Server")
    @PostMapping
    @PreAuthorize("hasAuthority('server:list:create')")
    public Result<CreateServerResponse> create(@RequestHeader(value = "X-Workspace-Id", required = false) Long workspaceId, @Valid @RequestBody CreateServerRequest request) {
        return Result.success(new CreateServerResponse(serverService.create(workspaceId, request)));
    }

    @Operation(summary = "更新 Server 配置")
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('server:detail:update')")
    public Result<UpdateServerResponse> update(@PathVariable Long id, @Valid @RequestBody UpdateServerRequest request) {
        return Result.success(new UpdateServerResponse(serverService.update(id, request)));
    }

    @Operation(summary = "启动 Server")
    @PostMapping("/{id}/start")
    @PreAuthorize("hasAuthority('server:detail:start')")
    public Result<Void> start(@PathVariable Long id) {
        serverService.start(id);
        return Result.success();
    }

    @Operation(summary = "停止 Server")
    @PostMapping("/{id}/stop")
    @PreAuthorize("hasAuthority('server:detail:stop')")
    public Result<Void> stop(@PathVariable Long id) {
        serverService.stop(id);
        return Result.success();
    }

    @Operation(summary = "重启 Server")
    @PostMapping("/{id}/restart")
    @PreAuthorize("hasAuthority('server:detail:restart')")
    public Result<Void> restart(@PathVariable Long id) {
        serverService.restart(id);
        return Result.success();
    }

    @Operation(summary = "删除 Server")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('server:detail:delete')")
    public Result<Void> delete(@PathVariable Long id) {
        serverService.delete(id);
        return Result.success();
    }

    @Operation(summary = "查询 Server 详情")
    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('server:detail')")
    public Result<GetServerResponse> get(@PathVariable Long id) {
        return Result.success(new GetServerResponse(serverService.get(id)));
    }

    @Operation(summary = "查询 Server 连接信息与调用示例")
    @GetMapping("/{id}/connection")
    @PreAuthorize("hasAuthority('server:detail')")
    public Result<GetServerConnectionResponse> connection(@PathVariable Long id) {
        return Result.success(serverService.connectionInfo(id));
    }

    @Operation(summary = "查询 Server 健康状态与诊断")
    @GetMapping("/{id}/health")
    @PreAuthorize("hasAuthority('server:detail')")
    public Result<GetServerHealthResponse> health(@PathVariable Long id) {
        return Result.success(serverService.health(id));
    }

    @Operation(summary = "查询 Server 运行管理总览")
    @GetMapping("/{id}/management")
    @PreAuthorize("hasAuthority('server:detail')")
    public Result<GetServerManagementResponse> management(@PathVariable Long id,
                                                  @Valid @ModelAttribute GetServerManagementRequest request) {
        return Result.success(managementService.overview(id, request.getLogLimit()));
    }

    @Operation(summary = "按条件校验 Server 的历史请求记录")
    @PostMapping("/{id}/requests/verify")
    @PreAuthorize("hasAuthority('request_log:list')")
    public Result<VerifyServerRequestsResponse> verifyRequests(@PathVariable Long id,
                                                          @Valid @RequestBody VerifyServerRequestsRequest request) {
        return Result.success(requestVerificationService.verify(id, request));
    }

    @Operation(summary = "将单条请求记录录制为场景桩")
    @PostMapping("/{id}/requests/{logId}/record")
    @PreAuthorize("hasAuthority('scene:page:create')")
    public Result<RecordRequestResponse> recordRequest(@PathVariable Long id, @PathVariable Long logId) {
        return Result.success(requestRecordingService.record(id, logId));
    }

    @Operation(summary = "批量将请求记录录制为场景桩")
    @PostMapping("/{id}/requests/record-all")
    @PreAuthorize("hasAuthority('scene:page:create')")
    public Result<RecordAllRequestsResponse> recordAll(
            @PathVariable Long id,
            @Valid @ModelAttribute RecordAllRequestsRequest request) {
        int created = requestRecordingService.recordAll(id, request.getMaxScenes());
        return Result.success(new RecordAllRequestsResponse(created));
    }

    @Operation(summary = "分页查询 Server 列表")
    @GetMapping
    @PreAuthorize("hasAuthority('server:list')")
    public Result<Page<ListServerRow>> page(
            @RequestHeader(value = "X-Workspace-Id", required = false) Long workspaceId,
            @Valid @ModelAttribute ListServersRequest request) {
        return Result.success(serverService.page(new ServerPageQuery(workspaceId, request.getPage(), request.getSize(),
                request.getProtocol(), request.getStatus(), request.getEnvironment(), request.getTag(),
                request.getKeyword(), request.getSort(), request.getDirection())));
    }

    @Operation(summary = "分页查询 Server 的请求日志")
    @GetMapping("/{id}/requests")
    @PreAuthorize("hasAuthority('request_log:list')")
    public Result<Page<ListRequestLogRow>> requestLogs(
            @PathVariable Long id,
            @Valid @ModelAttribute ListServerRequestLogsRequest request) {
        return Result.success(requestLogService.pageByServer(new RequestLogPageQuery(
                id, request.getPage(), request.getSize(), request.getStatus(), request.getEndpointId())));
    }

    @Operation(summary = "查询 Server 的单个请求日志详情")
    @GetMapping("/{id}/requests/{logId}")
    @PreAuthorize("hasAuthority('request_log:list')")
    public Result<GetRequestLogResponse> requestLogDetail(@PathVariable Long id, @PathVariable Long logId) {
        return Result.success(new GetRequestLogResponse(requestLogService.getForServer(id, logId)));
    }

    @Operation(summary = "克隆 Server 及其端点与场景")
    @PostMapping("/{id}/clone")
    @PreAuthorize("hasAuthority('server:detail:clone')")
    public Result<CloneServerResponse> clone(@PathVariable Long id,
                                     @Valid @ModelAttribute CloneServerRequest request) {
        return Result.success(new CloneServerResponse(serverService.clone(id, request.getName())));
    }

    @Operation(summary = "导出 Server 配置")
    @GetMapping("/{id}/export")
    @PreAuthorize("hasAuthority('server:detail:export')")
    public Result<ExportServerResponse> exportConfig(@PathVariable Long id) {
        return Result.success(serverService.exportConfig(id));
    }

    @Operation(summary = "导入配置创建 Server")
    @PostMapping("/import")
    @PreAuthorize("hasAuthority('server:list:import')")
    public Result<ImportServerResponse> importConfig(
            @RequestHeader(value = "X-Workspace-Id", required = false) Long workspaceId,
            @Valid @RequestBody ImportServerRequest request) {
        return Result.success(new ImportServerResponse(serverService.importConfig(workspaceId,
                new ExportServerResponse(request.getServer(), request.getEndpoints()))));
    }
}
