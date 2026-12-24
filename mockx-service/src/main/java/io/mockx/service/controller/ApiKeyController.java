package io.mockx.service.controller;

import io.mockx.service.entity.enums.AuditEventEnum;
import io.mockx.service.web.Audited;

import io.mockx.common.web.Result;
import io.mockx.common.web.PageResp;

import io.mockx.service.response.apikey.CreateApiKeyResp;
import io.mockx.service.request.apikey.CreateApiKeyReq;
import io.mockx.service.request.apikey.RenameApiKeyReq;
import io.mockx.service.request.apikey.PageApiKeysReq;
import io.mockx.service.response.apikey.PageApiKeyItem;
import io.mockx.service.service.ApiKeyService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;



@RestController
@RequestMapping("/api/api-keys")
public class ApiKeyController {

    private final ApiKeyService apiKeyService;

    public ApiKeyController(ApiKeyService apiKeyService) {
        this.apiKeyService = apiKeyService;
    }

    @Operation(summary = "创建 API Key 并返回完整密钥明文")
    @Audited(AuditEventEnum.API_KEY_CREATE)
    @PostMapping
    public Result<CreateApiKeyResp> create(@Valid @RequestBody CreateApiKeyReq request) {
        return Result.success(apiKeyService.create(request.getName()));
    }

    @Operation(summary = "分页查询当前用户的 API Key 列表")
    @GetMapping("/page")
    public Result<PageResp<PageApiKeyItem>> page(@Valid @ModelAttribute PageApiKeysReq request) {
        return Result.success(apiKeyService.page(request.safePageNumber(), request.safePageSize()));
    }

    @Operation(summary = "重命名 API Key（仅有效密钥）")
    @Audited(AuditEventEnum.API_KEY_RENAME)
    @PatchMapping("/{id}")
    public Result<Void> rename(@PathVariable Long id, @Valid @RequestBody RenameApiKeyReq request) {
        apiKeyService.rename(id, request.getName());
        return Result.success();
    }

    @Operation(summary = "吊销指定的 API Key（终态，立即失效）")
    @Audited(AuditEventEnum.API_KEY_REVOKE)
    @PostMapping("/{id}/revoke")
    public Result<Void> revoke(@PathVariable Long id) {
        apiKeyService.revoke(id);
        return Result.success();
    }

    @Operation(summary = "物理删除已吊销的 API Key（从列表移除，不可恢复）")
    @Audited(AuditEventEnum.API_KEY_DELETE)
    @DeleteMapping("/{id}")
    public Result<Void> purge(@PathVariable Long id) {
        apiKeyService.purge(id);
        return Result.success();
    }
}
