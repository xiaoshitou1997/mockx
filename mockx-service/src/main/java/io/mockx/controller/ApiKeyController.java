package io.mockx.controller;

import io.mockx.ApiResponse;
import io.mockx.enums.Permission;
import io.mockx.security.RequirePermission;
import io.mockx.dto.apikey.ApiKeyCreatedView;
import io.mockx.dto.apikey.ApiKeyView;
import io.mockx.service.ApiKeyService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/api-keys")
public class ApiKeyController {

    private final ApiKeyService apiKeyService;

    public ApiKeyController(ApiKeyService apiKeyService) {
        this.apiKeyService = apiKeyService;
    }

    @PostMapping
    @RequirePermission(Permission.API_KEY_MANAGE)
    public ApiResponse<ApiKeyCreatedView> create(@RequestBody Map<String, String> body) {
        return ApiResponse.ok(apiKeyService.create(body.getOrDefault("name", "default")));
    }

    @GetMapping
    @RequirePermission(Permission.API_KEY_MANAGE)
    public ApiResponse<List<ApiKeyView>> list() {
        return ApiResponse.ok(apiKeyService.list());
    }

    @DeleteMapping("/{id}")
    @RequirePermission(Permission.API_KEY_MANAGE)
    public ApiResponse<Void> revoke(@PathVariable Long id) {
        apiKeyService.revoke(id);
        return ApiResponse.ok();
    }
}
