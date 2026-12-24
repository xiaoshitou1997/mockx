package io.mockx.service.controller;

import io.mockx.service.entity.enums.AuditEventEnum;
import io.mockx.service.web.Audited;

import io.mockx.common.util.JsonUtils;
import io.mockx.common.web.Result;
import io.mockx.common.web.PageResp;
import io.mockx.service.request.template.CreateTemplateFromServerReq;
import io.mockx.service.request.template.RenameTemplateReq;
import io.mockx.service.response.template.CreateTemplateFromServerResp;
import io.mockx.service.response.template.GetTemplateResp;
import io.mockx.service.response.template.ServerTemplate;
import io.mockx.service.request.template.ImportTemplateReq;
import io.mockx.service.response.template.ImportTemplateResp;
import io.mockx.service.request.template.InstantiateTemplateReq;
import io.mockx.service.response.template.InstantiateTemplateResp;
import io.mockx.service.response.template.PageTemplateItem;
import io.mockx.service.service.TemplateInstantiationRequest;
import io.mockx.service.service.TemplateService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.Valid;
import io.mockx.service.request.template.PageTemplatesReq;
import io.mockx.service.service.TemplatePageQuery;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import io.swagger.v3.oas.annotations.Operation;

import java.nio.charset.StandardCharsets;


@RestController
@Validated
@RequestMapping("/api/templates")
public class TemplateController {

    private final TemplateService templateService;

    public TemplateController(TemplateService templateService) {
        this.templateService = templateService;
    }

    @Operation(summary = "分页查询模板列表")
    @GetMapping
    public Result<PageResp<PageTemplateItem>> page(@Valid @ModelAttribute PageTemplatesReq request) {
        return Result.success(templateService.page(new TemplatePageQuery(request.safePageNumber(), request.safePageSize(), request.getKeyword(),
                request.getProtocol(), request.getCategory(), request.getScope())));
    }

    @Operation(summary = "查询模板详情")
    @GetMapping("/{id}")
    public Result<GetTemplateResp> getTemplate(@PathVariable Long id) {
        return Result.success(templateService.detail(id));
    }

    @Operation(summary = "导出模板定义（下载 JSON 文件）")
    @GetMapping("/{id}/export")
    public ResponseEntity<byte[]> exportTemplate(@PathVariable Long id) {
        ServerTemplate definition = templateService.exportTemplate(id);
        byte[] body = JsonUtils.write(definition).getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(definition.getName() + ".json", StandardCharsets.UTF_8).build().toString())
                .body(body);
    }

    @Operation(summary = "从模板实例化新 Server")
    @Audited(AuditEventEnum.TEMPLATE_INSTANTIATE)
    @PostMapping("/{id}/instantiate")
    public Result<InstantiateTemplateResp> instantiate(@PathVariable Long id,
                                                   @Valid @RequestBody InstantiateTemplateReq request) {
        return Result.success(templateService.instantiate(new TemplateInstantiationRequest(
                id, request.getWorkspaceId(), request.getServerName(), request.getPort())));
    }

    @Operation(summary = "导入模板定义")
    @Audited(AuditEventEnum.TEMPLATE_IMPORT)
    @PostMapping("/import")
    public Result<ImportTemplateResp> importTemplate(@Valid @RequestBody ImportTemplateReq request) {
        return Result.success(templateService.importTemplate(request.getTemplate()));
    }

    @Operation(summary = "由现有 Server 创建模板")
    @Audited(AuditEventEnum.TEMPLATE_CREATE)
    @PostMapping("/from-server/{serverId}")
    public Result<CreateTemplateFromServerResp> createFromServer(
            @PathVariable Long serverId,
            @Valid @RequestBody CreateTemplateFromServerReq request) {
        return Result.success(templateService.createFromServer(serverId, request));
    }

    @Operation(summary = "重命名模板（系统内置模板不可修改）")
    @Audited(AuditEventEnum.TEMPLATE_RENAME)
    @PatchMapping("/{id}")
    public Result<Void> rename(@PathVariable Long id, @Valid @RequestBody RenameTemplateReq request) {
        templateService.rename(id, request.getName());
        return Result.success();
    }

    @Operation(summary = "删除模板")
    @Audited(AuditEventEnum.TEMPLATE_DELETE)
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        templateService.delete(id);
        return Result.success();
    }

}
