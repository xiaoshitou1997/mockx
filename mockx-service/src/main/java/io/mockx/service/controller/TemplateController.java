package io.mockx.service.controller;

import io.mockx.common.util.JsonUtils;
import io.mockx.common.web.Result;
import io.mockx.common.web.PageResp;
import io.mockx.service.request.template.CreateTemplateFromServerReq;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;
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
    @PreAuthorize("hasAuthority('template:list')")
    public Result<PageResp<PageTemplateItem>> page(@Valid @ModelAttribute PageTemplatesReq request) {
        return Result.success(templateService.page(new TemplatePageQuery(request.safePageNumber(), request.safePageSize(), request.getKeyword(),
                request.getProtocol(), request.getCategory(), request.getScope())));
    }

    @Operation(summary = "查询模板详情")
    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('template:list')")
    public Result<GetTemplateResp> getTemplate(@PathVariable Long id) {
        return Result.success(templateService.detail(id));
    }

    @Operation(summary = "导出模板定义（下载 JSON 文件）")
    @GetMapping("/{id}/export")
    @PreAuthorize("hasAuthority('template:list')")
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
    @PostMapping("/{id}/instantiate")
    @PreAuthorize("hasAuthority('template:list:instantiate')")
    public Result<InstantiateTemplateResp> instantiate(@PathVariable Long id,
                                                   @Valid @RequestBody InstantiateTemplateReq request) {
        return Result.success(templateService.instantiate(new TemplateInstantiationRequest(
                id, request.getWorkspaceId(), request.getServerName(), request.getPort())));
    }

    @Operation(summary = "导入模板定义")
    @PostMapping("/import")
    @PreAuthorize("hasAuthority('template:list:import')")
    public Result<ImportTemplateResp> importTemplate(@Valid @RequestBody ImportTemplateReq request) {
        return Result.success(templateService.importTemplate(request.getTemplate()));
    }

    @Operation(summary = "由现有 Server 创建模板")
    @PostMapping("/from-server/{serverId}")
    @PreAuthorize("hasAuthority('template:list:create')")
    public Result<CreateTemplateFromServerResp> createFromServer(
            @PathVariable Long serverId,
            @Valid @RequestBody CreateTemplateFromServerReq request) {
        return Result.success(templateService.createFromServer(serverId, request));
    }

    @Operation(summary = "删除模板")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('template:list:delete')")
    public Result<Void> delete(@PathVariable Long id) {
        templateService.delete(id);
        return Result.success();
    }

}
