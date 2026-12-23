package io.mockx.service.controller;

import io.mockx.service.entity.enums.AuditEventEnum;
import io.mockx.service.web.Audited;

import io.mockx.common.web.Result;
import io.mockx.common.web.PageResp;
import io.mockx.service.request.endpoint.CreateEndpointReq;
import io.mockx.service.response.endpoint.CreateEndpointResp;
import io.mockx.service.response.endpoint.GetEndpointResp;
import io.mockx.service.response.endpoint.PageEndpointItem;
import io.mockx.service.request.endpoint.UpdateEndpointReq;
import io.mockx.service.service.EndpointService;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.validation.annotation.Validated;

import io.mockx.service.request.endpoint.PageEndpointsReq;
import org.springframework.web.bind.annotation.ModelAttribute;
import io.swagger.v3.oas.annotations.Operation;


@RestController
@Validated
public class EndpointController {

    private final EndpointService endpointService;

    public EndpointController(EndpointService endpointService) {
        this.endpointService = endpointService;
    }

    @Operation(summary = "在 Server 下创建 Endpoint")
    @Audited(AuditEventEnum.ENDPOINT_CREATE)
    @PostMapping("/api/servers/{serverId}/endpoints")
    public Result<CreateEndpointResp> create(@PathVariable Long serverId,
                                         @Valid @RequestBody CreateEndpointReq request) {
        return Result.success(endpointService.create(serverId, request));
    }

    @Operation(summary = "分页查询 Server 下的 Endpoint")
    @GetMapping("/api/servers/{serverId}/endpoints/page")
    public Result<PageResp<PageEndpointItem>> page(@PathVariable Long serverId,
                                                      @Valid @ModelAttribute PageEndpointsReq request) {
        return Result.success(endpointService.pageByServer(serverId, request.safePageNumber(), request.safePageSize()));
    }

    @Operation(summary = "查询 Endpoint 详情")
    @GetMapping("/api/endpoints/{id}")
    public Result<GetEndpointResp> get(@PathVariable Long id) {
        return Result.success(endpointService.get(id));
    }

    @Operation(summary = "更新 Endpoint")
    @Audited(AuditEventEnum.ENDPOINT_UPDATE)
    @PutMapping("/api/endpoints/{id}")
    public Result<Void> update(@PathVariable Long id,
                                         @Valid @RequestBody UpdateEndpointReq request) {
        endpointService.update(id, request);
        return Result.success();
    }

    @Operation(summary = "删除 Endpoint")
    @Audited(AuditEventEnum.ENDPOINT_DELETE)
    @DeleteMapping("/api/endpoints/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        endpointService.delete(id);
        return Result.success();
    }
}
