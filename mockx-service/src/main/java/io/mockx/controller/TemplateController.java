package io.mockx.controller;

import io.mockx.common.web.Page;
import io.mockx.dto.template.CreateTemplateFromServerRequest;
import io.mockx.dto.template.CreateTemplateFromServerResponse;
import io.mockx.dto.template.ExportTemplateResponse;
import io.mockx.dto.template.GetTemplateResponse;
import io.mockx.dto.template.ImportTemplateRequest;
import io.mockx.dto.template.ImportTemplateResponse;
import io.mockx.dto.template.InstantiateTemplateRequest;
import io.mockx.dto.template.InstantiateTemplateResponse;
import io.mockx.dto.template.ListTemplateRow;
import io.mockx.service.TemplateInstantiationRequest;
import io.mockx.service.TemplateService;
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
import io.mockx.dto.template.ListTemplatesRequest;
import io.mockx.service.TemplatePageQuery;
import org.springframework.web.bind.annotation.ModelAttribute;
import io.swagger.v3.oas.annotations.Operation;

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
    public Page<ListTemplateRow> list(@Valid @ModelAttribute ListTemplatesRequest request) {
        return templateService.page(new TemplatePageQuery(request.page(), request.size(), request.getKeyword(),
                request.getProtocol(), request.getCategory(), request.getScope()));
    }

    @Operation(summary = "查询模板详情")
    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('template:list')")
    public GetTemplateResponse detail(@PathVariable Long id) {
        return templateService.detail(id);
    }

    @Operation(summary = "导出模板定义")
    @GetMapping("/{id}/export")
    @PreAuthorize("hasAuthority('template:list')")
    public ExportTemplateResponse exportTemplate(@PathVariable Long id) {
        return new ExportTemplateResponse(templateService.exportTemplate(id));
    }

    @Operation(summary = "从模板实例化新 Server")
    @PostMapping("/{id}/instantiate")
    @PreAuthorize("hasAuthority('template:list:instantiate')")
    public InstantiateTemplateResponse instantiate(@PathVariable Long id,
                                                   @Valid @RequestBody InstantiateTemplateRequest request) {
        Long serverId = templateService.instantiate(new TemplateInstantiationRequest(
                id, request.getWorkspaceId(), request.getServerName(), request.getPort()));
        return new InstantiateTemplateResponse(serverId);
    }

    @Operation(summary = "导入模板定义")
    @PostMapping("/import")
    @PreAuthorize("hasAuthority('template:list:import')")
    public ImportTemplateResponse importTemplate(@Valid @RequestBody ImportTemplateRequest request) {
        Long id = templateService.importTemplate(request.getTemplate());
        return new ImportTemplateResponse(id);
    }

    @Operation(summary = "由现有 Server 创建模板")
    @PostMapping("/from-server/{serverId}")
    @PreAuthorize("hasAuthority('template:list:create')")
    public CreateTemplateFromServerResponse createFromServer(
            @PathVariable Long serverId,
            @Valid @RequestBody CreateTemplateFromServerRequest request) {
        return new CreateTemplateFromServerResponse(templateService.createFromServer(serverId, request));
    }

    @Operation(summary = "删除模板")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('template:list:delete')")
    public void delete(@PathVariable Long id) {
        templateService.delete(id);
    }

}
