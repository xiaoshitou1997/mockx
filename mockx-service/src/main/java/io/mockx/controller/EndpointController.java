package io.mockx.controller;

import io.mockx.common.web.ApiResponse;
import io.mockx.enums.Permission;
import io.mockx.security.RequirePermission;
import io.mockx.common.web.Page;
import io.mockx.dto.endpoint.CreateEndpointRequest;
import io.mockx.dto.endpoint.EndpointView;
import io.mockx.dto.endpoint.UpdateEndpointRequest;
import io.mockx.service.EndpointService;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@RestController
public class EndpointController {

    private final EndpointService endpointService;

    public EndpointController(EndpointService endpointService) {
        this.endpointService = endpointService;
    }

    @PostMapping("/api/servers/{serverId}/endpoints")
    @RequirePermission(Permission.ENDPOINT_MANAGE)
    public ApiResponse<EndpointView> create(@PathVariable Long serverId,
                                            @Valid @RequestBody CreateEndpointRequest request) {
        return ApiResponse.ok(endpointService.create(serverId, request));
    }

    @GetMapping("/api/servers/{serverId}/endpoints")
    @RequirePermission(Permission.SERVER_VIEW)
    public ApiResponse<Page<EndpointView>> list(@PathVariable Long serverId) {
        // 子资源全量列表包固定分页结构（rows 全量、total=rows.size()，规模受业务约束，分页豁免见 HLD）
        var rows = endpointService.listByServer(serverId);
        return ApiResponse.ok(new Page<>(rows, rows.size()));
    }

    @GetMapping("/api/servers/{serverId}/endpoints/page")
    @RequirePermission(Permission.SERVER_VIEW)
    public ApiResponse<Page<EndpointView>> page(@PathVariable Long serverId,
                                                      @RequestParam(defaultValue = "1") long page,
                                                      @RequestParam(defaultValue = "10") long size) {
        return ApiResponse.ok(endpointService.pageByServer(serverId, page, size));
    }

    @GetMapping("/api/endpoints/{id}")
    @RequirePermission(Permission.SERVER_VIEW)
    public ApiResponse<EndpointView> get(@PathVariable Long id) {
        return ApiResponse.ok(endpointService.get(id));
    }

    @PutMapping("/api/endpoints/{id}")
    @RequirePermission(Permission.ENDPOINT_MANAGE)
    public ApiResponse<EndpointView> update(@PathVariable Long id,
                                            @Valid @RequestBody UpdateEndpointRequest request) {
        return ApiResponse.ok(endpointService.update(id, request));
    }

    @DeleteMapping("/api/endpoints/{id}")
    @RequirePermission(Permission.ENDPOINT_MANAGE)
    public ApiResponse<Void> delete(@PathVariable Long id) {
        endpointService.delete(id);
        return ApiResponse.ok();
    }
}
