package io.mockx.controller;

import io.mockx.common.web.Page;

import io.mockx.common.web.ApiResponse;
import io.mockx.dto.apikey.ApiKeyCreatedView;
import io.mockx.dto.apikey.ApiKeyView;
import io.mockx.dto.apikey.CreateApiKeyRequest;
import io.mockx.enums.Permission;
import io.mockx.security.RequirePermission;
import io.mockx.service.ApiKeyService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

import java.util.List;

@RestController
@RequestMapping("/api/api-keys")
public class ApiKeyController {

    private final ApiKeyService apiKeyService;

    public ApiKeyController(ApiKeyService apiKeyService) {
        this.apiKeyService = apiKeyService;
    }

    @PostMapping
    @RequirePermission(Permission.API_KEY_MANAGE)
    public ApiResponse<ApiKeyCreatedView> create(@Valid @RequestBody(required = false) CreateApiKeyRequest request) {
        String name = request == null || request.getName() == null || request.getName().isBlank()
                ? "default" : request.getName().trim();
        return ApiResponse.ok(apiKeyService.create(name));
    }

    @GetMapping
    @RequirePermission(Permission.API_KEY_MANAGE)
    public ApiResponse<Page<ApiKeyView>> list() {
        // 子资源全量列表包固定分页结构（rows 全量、total=rows.size()，规模受业务约束，分页豁免见 HLD）
        var rows = apiKeyService.list();
        return ApiResponse.ok(new Page<>(rows, rows.size()));
    }

    @DeleteMapping("/{id}")
    @RequirePermission(Permission.API_KEY_MANAGE)
    public ApiResponse<Void> revoke(@PathVariable Long id) {
        apiKeyService.revoke(id);
        return ApiResponse.ok();
    }
}
