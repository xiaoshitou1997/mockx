package io.mockx.service.controller;

import io.mockx.common.web.Result;
import io.mockx.common.web.Page;
import io.mockx.service.request.endpoint.CreateEndpointRequest;
import io.mockx.service.response.endpoint.CreateEndpointResponse;
import io.mockx.service.response.endpoint.GetEndpointResponse;
import io.mockx.service.response.endpoint.ListEndpointRow;
import io.mockx.service.request.endpoint.UpdateEndpointRequest;
import io.mockx.service.response.endpoint.UpdateEndpointResponse;
import io.mockx.service.service.EndpointService;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;

import io.mockx.service.request.endpoint.ListEndpointsRequest;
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
    @PostMapping("/api/servers/{serverId}/endpoints")
    @PreAuthorize("hasAuthority('endpoint:page:create')")
    public Result<CreateEndpointResponse> create(@PathVariable Long serverId,
                                         @Valid @RequestBody CreateEndpointRequest request) {
        return Result.success(new CreateEndpointResponse(endpointService.create(serverId, request)));
    }

    @Operation(summary = "查询 Server 下的全部 Endpoint")
    @GetMapping("/api/servers/{serverId}/endpoints")
    @PreAuthorize("hasAuthority('endpoint:page')")
    public Result<Page<ListEndpointRow>> list(@PathVariable Long serverId) {
        var rows = endpointService.listByServer(serverId);
        return Result.success(new Page<>(rows, rows.size()));
    }

    @Operation(summary = "分页查询 Server 下的 Endpoint")
    @GetMapping("/api/servers/{serverId}/endpoints/page")
    @PreAuthorize("hasAuthority('endpoint:page')")
    public Result<Page<ListEndpointRow>> page(@PathVariable Long serverId,
                                                      @Valid @ModelAttribute ListEndpointsRequest request) {
        return Result.success(endpointService.pageByServer(serverId, request.getPage(), request.getSize()));
    }

    @Operation(summary = "查询 Endpoint 详情")
    @GetMapping("/api/endpoints/{id}")
    @PreAuthorize("hasAuthority('endpoint:page')")
    public Result<GetEndpointResponse> get(@PathVariable Long id) {
        return Result.success(new GetEndpointResponse(endpointService.get(id)));
    }

    @Operation(summary = "更新 Endpoint")
    @PutMapping("/api/endpoints/{id}")
    @PreAuthorize("hasAuthority('endpoint:page:update')")
    public Result<UpdateEndpointResponse> update(@PathVariable Long id,
                                         @Valid @RequestBody UpdateEndpointRequest request) {
        return Result.success(new UpdateEndpointResponse(endpointService.update(id, request)));
    }

    @Operation(summary = "删除 Endpoint")
    @DeleteMapping("/api/endpoints/{id}")
    @PreAuthorize("hasAuthority('endpoint:page:delete')")
    public Result<Void> delete(@PathVariable Long id) {
        endpointService.delete(id);
        return Result.success();
    }
}
