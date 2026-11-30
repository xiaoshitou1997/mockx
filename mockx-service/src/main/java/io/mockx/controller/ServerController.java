package io.mockx.controller;

import io.mockx.dto.server.GetServerManagementResponse;
import io.mockx.dto.server.GetServerManagementRequest;
import io.mockx.dto.server.CloneServerRequest;
import io.mockx.dto.server.CloneServerResponse;
import io.mockx.dto.server.CreateServerResponse;
import io.mockx.dto.server.ImportServerRequest;
import io.mockx.dto.server.ImportServerResponse;
import io.mockx.dto.server.RecordAllRequestsRequest;
import io.mockx.dto.server.RecordAllRequestsResponse;
import io.mockx.dto.server.ExportServerResponse;
import io.mockx.common.web.Page;
import io.mockx.dto.server.GetServerConnectionResponse;
import io.mockx.dto.server.CreateServerRequest;
import io.mockx.dto.server.GetServerResponse;
import io.mockx.dto.server.ListServerRow;
import io.mockx.dto.server.GetServerHealthResponse;
import io.mockx.dto.server.UpdateServerRequest;
import io.mockx.dto.server.UpdateServerResponse;
import io.mockx.dto.requestlog.VerifyServerRequestsResponse;
import io.mockx.dto.requestlog.VerifyServerRequestsRequest;
import io.mockx.dto.requestlog.GetRequestLogResponse;
import io.mockx.dto.requestlog.RecordRequestResponse;
import io.mockx.dto.requestlog.ListServerRequestLogsRequest;
import io.mockx.dto.requestlog.ListRequestLogRow;
import io.mockx.service.ManagementService;
import io.mockx.service.RequestLogPageQuery;
import io.mockx.service.RequestLogService;
import io.mockx.service.RequestRecordingService;
import io.mockx.service.RequestVerificationService;
import io.mockx.service.ServerService;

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
import io.mockx.dto.server.ListServersRequest;
import io.mockx.service.ServerPageQuery;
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
    public CreateServerResponse create(@RequestHeader(value = "X-Workspace-Id", required = false) Long workspaceId, @Valid @RequestBody CreateServerRequest request) {
        return new CreateServerResponse(serverService.create(workspaceId, request));
    }

    @Operation(summary = "更新 Server 配置")
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('server:detail:update')")
    public UpdateServerResponse update(@PathVariable Long id, @Valid @RequestBody UpdateServerRequest request) {
        return new UpdateServerResponse(serverService.update(id, request));
    }

    @Operation(summary = "启动 Server")
    @PostMapping("/{id}/start")
    @PreAuthorize("hasAuthority('server:detail:start')")
    public void start(@PathVariable Long id) {
        serverService.start(id);
    }

    @Operation(summary = "停止 Server")
    @PostMapping("/{id}/stop")
    @PreAuthorize("hasAuthority('server:detail:stop')")
    public void stop(@PathVariable Long id) {
        serverService.stop(id);
    }

    @Operation(summary = "重启 Server")
    @PostMapping("/{id}/restart")
    @PreAuthorize("hasAuthority('server:detail:restart')")
    public void restart(@PathVariable Long id) {
        serverService.restart(id);
    }

    @Operation(summary = "删除 Server")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('server:detail:delete')")
    public void delete(@PathVariable Long id) {
        serverService.delete(id);
    }

    @Operation(summary = "查询 Server 详情")
    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('server:detail')")
    public GetServerResponse get(@PathVariable Long id) {
        return new GetServerResponse(serverService.get(id));
    }

    @Operation(summary = "查询 Server 连接信息与调用示例")
    @GetMapping("/{id}/connection")
    @PreAuthorize("hasAuthority('server:detail')")
    public GetServerConnectionResponse connection(@PathVariable Long id) {
        return serverService.connectionInfo(id);
    }

    @Operation(summary = "查询 Server 健康状态与诊断")
    @GetMapping("/{id}/health")
    @PreAuthorize("hasAuthority('server:detail')")
    public GetServerHealthResponse health(@PathVariable Long id) {
        return serverService.health(id);
    }

    @Operation(summary = "查询 Server 运行管理总览")
    @GetMapping("/{id}/management")
    @PreAuthorize("hasAuthority('server:detail')")
    public GetServerManagementResponse management(@PathVariable Long id,
                                                  @Valid @ModelAttribute GetServerManagementRequest request) {
        return managementService.overview(id, request.getLogLimit());
    }

    @Operation(summary = "按条件校验 Server 的历史请求记录")
    @PostMapping("/{id}/requests/verify")
    @PreAuthorize("hasAuthority('request_log:list')")
    public VerifyServerRequestsResponse verifyRequests(@PathVariable Long id,
                                                          @Valid @RequestBody VerifyServerRequestsRequest request) {
        return requestVerificationService.verify(id, request);
    }

    @Operation(summary = "将单条请求记录录制为场景桩")
    @PostMapping("/{id}/requests/{logId}/record")
    @PreAuthorize("hasAuthority('scene:page:create')")
    public RecordRequestResponse recordRequest(@PathVariable Long id, @PathVariable Long logId) {
        return requestRecordingService.record(id, logId);
    }

    @Operation(summary = "批量将请求记录录制为场景桩")
    @PostMapping("/{id}/requests/record-all")
    @PreAuthorize("hasAuthority('scene:page:create')")
    public RecordAllRequestsResponse recordAll(
            @PathVariable Long id,
            @Valid @ModelAttribute RecordAllRequestsRequest request) {
        int created = requestRecordingService.recordAll(id, request.getMaxScenes());
        return new RecordAllRequestsResponse(created);
    }

    @Operation(summary = "分页查询 Server 列表")
    @GetMapping
    @PreAuthorize("hasAuthority('server:list')")
    public Page<ListServerRow> page(
            @RequestHeader(value = "X-Workspace-Id", required = false) Long workspaceId,
            @Valid @ModelAttribute ListServersRequest request) {
        return serverService.page(new ServerPageQuery(workspaceId, request.page(), request.size(),
                request.getProtocol(), request.getStatus(), request.getEnvironment(), request.getTag(),
                request.getKeyword(), request.getSort(), request.getDirection()));
    }

    @Operation(summary = "分页查询 Server 的请求日志")
    @GetMapping("/{id}/requests")
    @PreAuthorize("hasAuthority('request_log:list')")
    public Page<ListRequestLogRow> requestLogs(
            @PathVariable Long id,
            @Valid @ModelAttribute ListServerRequestLogsRequest request) {
        return requestLogService.pageByServer(new RequestLogPageQuery(
                id, request.page(), request.size(), request.getStatus(), request.getEndpointId()));
    }

    @Operation(summary = "查询 Server 的单个请求日志详情")
    @GetMapping("/{id}/requests/{logId}")
    @PreAuthorize("hasAuthority('request_log:list')")
    public GetRequestLogResponse requestLogDetail(@PathVariable Long id, @PathVariable Long logId) {
        return new GetRequestLogResponse(requestLogService.getForServer(id, logId));
    }

    @Operation(summary = "克隆 Server 及其端点与场景")
    @PostMapping("/{id}/clone")
    @PreAuthorize("hasAuthority('server:detail:clone')")
    public CloneServerResponse clone(@PathVariable Long id,
                                     @Valid @ModelAttribute CloneServerRequest request) {
        return new CloneServerResponse(serverService.clone(id, request.getName()));
    }

    @Operation(summary = "导出 Server 配置")
    @GetMapping("/{id}/export")
    @PreAuthorize("hasAuthority('server:detail:export')")
    public ExportServerResponse exportConfig(@PathVariable Long id) {
        return serverService.exportConfig(id);
    }

    @Operation(summary = "导入配置创建 Server")
    @PostMapping("/import")
    @PreAuthorize("hasAuthority('server:list:import')")
    public ImportServerResponse importConfig(
            @RequestHeader(value = "X-Workspace-Id", required = false) Long workspaceId,
            @Valid @RequestBody ImportServerRequest request) {
        return new ImportServerResponse(serverService.importConfig(workspaceId,
                new ExportServerResponse(request.getServer(), request.getEndpoints())));
    }
}
