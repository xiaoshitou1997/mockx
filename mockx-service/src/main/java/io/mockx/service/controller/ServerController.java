package io.mockx.service.controller;

import io.mockx.service.entity.enums.AuditEventEnum;
import io.mockx.service.web.Audited;

import io.mockx.common.web.Result;
import io.mockx.service.response.server.GetServerManagementResp;
import io.mockx.service.request.server.GetServerManagementReq;
import io.mockx.service.request.server.CloneServerReq;
import io.mockx.service.response.server.CloneServerResp;
import io.mockx.service.response.server.CreateServerResp;
import io.mockx.service.request.server.ImportServerReq;
import io.mockx.service.response.server.ImportServerResp;
import io.mockx.service.request.server.RecordAllRequestsReq;
import io.mockx.service.response.server.RecordAllRequestsResp;
import io.mockx.service.response.server.ExportServerResp;
import io.mockx.common.web.PageResp;
import java.util.Map;
import io.mockx.service.response.server.GetServerConnectionResp;
import io.mockx.service.request.server.CreateServerReq;
import io.mockx.service.response.server.GetServerResp;
import io.mockx.service.response.server.PageServerItem;
import io.mockx.service.response.server.GetServerHealthResp;
import io.mockx.service.request.server.UpdateServerReq;
import io.mockx.service.response.requestlog.VerifyServerRequestsResp;
import io.mockx.service.request.requestlog.VerifyServerRequestsReq;
import io.mockx.service.response.requestlog.GetRequestLogResp;
import io.mockx.service.response.requestlog.RecordRequestResp;
import io.mockx.service.request.requestlog.PageServerRequestLogsReq;
import io.mockx.service.response.requestlog.PageRequestLogItem;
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
import io.mockx.service.request.server.PageServersReq;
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
    @Audited(AuditEventEnum.SERVER_CREATE)
    @PostMapping
    public Result<CreateServerResp> create(@RequestHeader(value = "X-Workspace-Id", required = false) Long workspaceId, @Valid @RequestBody CreateServerReq request) {
        return Result.success(serverService.create(workspaceId, request));
    }

    @Operation(summary = "更新 Server 配置")
    @Audited(AuditEventEnum.SERVER_UPDATE)
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody UpdateServerReq request) {
        serverService.update(id, request);
        return Result.success();
    }

    @Operation(summary = "启动 Server")
    @Audited(AuditEventEnum.SERVER_START)
    @PostMapping("/{id}/start")
    public Result<Void> start(@PathVariable Long id) {
        serverService.start(id);
        return Result.success();
    }

    @Operation(summary = "停止 Server")
    @Audited(AuditEventEnum.SERVER_STOP)
    @PostMapping("/{id}/stop")
    public Result<Void> stop(@PathVariable Long id) {
        serverService.stop(id);
        return Result.success();
    }

    @Operation(summary = "重启 Server")
    @Audited(AuditEventEnum.SERVER_RESTART)
    @PostMapping("/{id}/restart")
    public Result<Void> restart(@PathVariable Long id) {
        serverService.restart(id);
        return Result.success();
    }

    @Operation(summary = "删除 Server")
    @Audited(AuditEventEnum.SERVER_DELETE)
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        serverService.delete(id);
        return Result.success();
    }

    @Operation(summary = "查询 Server 详情")
    @GetMapping("/{id}")
    public Result<GetServerResp> get(@PathVariable Long id) {
        return Result.success(serverService.get(id));
    }

    @Operation(summary = "查询 Server 连接信息与调用示例")
    @GetMapping("/{id}/connection")
    public Result<GetServerConnectionResp> getConnection(@PathVariable Long id) {
        return Result.success(serverService.getConnectionInfo(id));
    }

    @Operation(summary = "查询 Server 健康状态与诊断")
    @GetMapping("/{id}/health")
    public Result<GetServerHealthResp> getHealth(@PathVariable Long id) {
        return Result.success(serverService.getHealth(id));
    }

    @Operation(summary = "查询 Server 运行管理总览")
    @GetMapping("/{id}/management")
    public Result<GetServerManagementResp> getManagement(@PathVariable Long id,
                                                  @Valid @ModelAttribute GetServerManagementReq request) {
        return Result.success(managementService.getOverview(id, request.getLogLimit()));
    }

    @Operation(summary = "按条件校验 Server 的历史请求记录")
    @PostMapping("/{id}/requests/verify")
    public Result<VerifyServerRequestsResp> verifyRequests(@PathVariable Long id,
                                                          @Valid @RequestBody VerifyServerRequestsReq request) {
        return Result.success(requestVerificationService.verifyRequest(id, request));
    }

    @Operation(summary = "将单条请求记录录制为场景桩")
    @Audited(AuditEventEnum.SERVER_REQUEST_RECORD)
    @PostMapping("/{id}/requests/{logId}/record")
    public Result<RecordRequestResp> recordRequest(@PathVariable Long id, @PathVariable Long logId) {
        return Result.success(requestRecordingService.record(id, logId));
    }

    @Operation(summary = "批量将请求记录录制为场景桩")
    @Audited(AuditEventEnum.SERVER_REQUEST_RECORD)
    @PostMapping("/{id}/requests/record-all")
    public Result<RecordAllRequestsResp> recordAll(
            @PathVariable Long id,
            @Valid @ModelAttribute RecordAllRequestsReq request) {
        return Result.success(requestRecordingService.recordAll(id, request.getMaxScenes()));
    }

    @Operation(summary = "分页查询 Server 列表")
    @GetMapping
    public Result<PageResp<PageServerItem>> page(
            @RequestHeader(value = "X-Workspace-Id", required = false) Long workspaceId,
            @Valid @ModelAttribute PageServersReq request) {
        return Result.success(serverService.page(new ServerPageQuery(workspaceId, request.safePageNumber(), request.safePageSize(),
                request.getProtocol(), request.getStatus(), request.getEnvironment(), request.getTag(),
                request.getKeyword())));
    }

    @Operation(summary = "按状态分组计数（筛选 Tabs 徽标）：与列表同筛选条件去掉状态维度")
    @GetMapping("/stats")
    public Result<Map<String, Long>> stats(
            @RequestHeader(value = "X-Workspace-Id", required = false) Long workspaceId,
            @Valid @ModelAttribute PageServersReq request) {
        return Result.success(serverService.stats(new ServerPageQuery(workspaceId, 1, 1,
                request.getProtocol(), request.getStatus(), request.getEnvironment(), request.getTag(),
                request.getKeyword())));
    }

    @Operation(summary = "分页查询 Server 的请求日志")
    @GetMapping("/{id}/requests")
    public Result<PageResp<PageRequestLogItem>> pageRequestLogs(
            @PathVariable Long id,
            @Valid @ModelAttribute PageServerRequestLogsReq request) {
        return Result.success(requestLogService.pageByServer(new RequestLogPageQuery(
                id, request.safePageNumber(), request.safePageSize(), request.getStatus(), request.getEndpointId())));
    }

    @Operation(summary = "查询 Server 的单个请求日志详情")
    @GetMapping("/{id}/requests/{logId}")
    public Result<GetRequestLogResp> getRequestLogDetail(@PathVariable Long id, @PathVariable Long logId) {
        return Result.success(requestLogService.getForServer(id, logId));
    }

    @Operation(summary = "克隆 Server 及其端点与场景")
    @Audited(AuditEventEnum.SERVER_CREATE)
    @PostMapping("/{id}/clone")
    public Result<CloneServerResp> clone(@PathVariable Long id,
                                     @Valid @ModelAttribute CloneServerReq request) {
        return Result.success(serverService.clone(id, request.getName()));
    }

    @Operation(summary = "导出 Server 配置")
    @GetMapping("/{id}/export")
    public Result<ExportServerResp> exportConfig(@PathVariable Long id) {
        return Result.success(serverService.exportConfig(id));
    }

    @Operation(summary = "导入配置创建 Server")
    @Audited(AuditEventEnum.SERVER_CREATE)
    @PostMapping("/import")
    public Result<ImportServerResp> importConfig(
            @RequestHeader(value = "X-Workspace-Id", required = false) Long workspaceId,
            @Valid @RequestBody ImportServerReq request) {
        return Result.success(serverService.importConfig(workspaceId,
                new ExportServerResp(request.getServer(), request.getEndpoints())));
    }
}
