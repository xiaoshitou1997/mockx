package io.mockx.service.controller;

import io.mockx.common.web.Result;
import io.mockx.common.web.PageResp;

import io.mockx.service.response.apikey.CreateApiKeyResponse;
import io.mockx.service.request.apikey.CreateApiKeyRequest;
import io.mockx.service.request.apikey.PageApiKeysRequest;
import io.mockx.service.response.apikey.PageApiKeyItem;
import io.mockx.service.service.ApiKeyService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;

import jakarta.validation.Valid;



@RestController
@RequestMapping("/api/api-keys")
public class ApiKeyController {

    private final ApiKeyService apiKeyService;

    public ApiKeyController(ApiKeyService apiKeyService) {
        this.apiKeyService = apiKeyService;
    }

    @Operation(summary = "创建 API Key 并返回完整密钥明文")
    @PostMapping
    @PreAuthorize("hasAuthority('api_key:list:create')")
    public Result<CreateApiKeyResponse> create(@Valid @RequestBody CreateApiKeyRequest request) {
        return Result.success(apiKeyService.create(request.getName()));
    }

    @Operation(summary = "分页查询当前用户的 API Key 列表")
    @GetMapping("/page")
    @PreAuthorize("hasAuthority('api_key:list')")
    public Result<PageResp<PageApiKeyItem>> page(@Valid @ModelAttribute PageApiKeysRequest request) {
        return Result.success(apiKeyService.page(request.safePageNumber(), request.safePageSize()));
    }


    @Operation(summary = "吊销指定的 API Key")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('api_key:list:revoke')")
    public Result<Void> revoke(@PathVariable Long id) {
        apiKeyService.revoke(id);
        return Result.success();
    }
}
