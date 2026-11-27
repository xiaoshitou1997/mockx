package io.mockx.controller;

import io.mockx.common.web.ApiResponse;
import io.mockx.common.web.Page;
import io.mockx.common.error.ServiceException;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.dto.template.InstantiateResultView;
import io.mockx.dto.template.CreateTemplateFromServerRequest;
import io.mockx.dto.template.InstantiateTemplateRequest;
import io.mockx.dto.template.ServerTemplate;
import io.mockx.dto.template.TemplateDetailEndpointView;
import io.mockx.dto.template.TemplateDetailSceneView;
import io.mockx.dto.template.TemplateDetailView;
import io.mockx.dto.template.TemplateSummaryView;
import io.mockx.dto.template.TemplateView;
import io.mockx.enums.Permission;
import io.mockx.security.RequirePermission;
import io.mockx.entity.TemplateEndpointEntity;
import io.mockx.entity.TemplateEntity;
import io.mockx.entity.TemplateSceneEntity;
import io.mockx.service.TemplateService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/templates")
public class TemplateController {

    private final TemplateService templateService;

    public TemplateController(TemplateService templateService) {
        this.templateService = templateService;
    }

    @GetMapping
    @RequirePermission(Permission.TEMPLATE_VIEW)
    public ApiResponse<Page<TemplateSummaryView>> list(
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "12") long size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String protocol,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String scope) {
        Page<TemplateEntity> result = templateService.page(page, size, keyword, protocol, category, scope);
        List<TemplateSummaryView> views = result.getRows().stream()
                .map(this::toSummary)
                .collect(Collectors.toList());
        return ApiResponse.ok(new Page<>(views, result.getTotal()));
    }

    @GetMapping("/{id}")
    @RequirePermission(Permission.TEMPLATE_VIEW)
    public ApiResponse<TemplateDetailView> detail(@PathVariable Long id) {
        TemplateView view = templateService.detail(id);
        TemplateEntity t = view.getTemplate();
        List<TemplateDetailEndpointView> endpoints = new ArrayList<>();
        for (TemplateEndpointEntity e : view.getEndpoints()) {
            List<TemplateDetailSceneView> scenes = new ArrayList<>();
            for (TemplateSceneEntity s : view.getScenesByEndpointId().getOrDefault(e.getId(), new ArrayList<>())) {
                scenes.add(new TemplateDetailSceneView(s.getId(), s.getName(), s.getSortOrder(),
                        s.getPriority(), s.getCondition(), s.getResponsePayload()));
            }
            endpoints.add(new TemplateDetailEndpointView(e.getId(), e.getName(), e.getSortOrder(),
                    e.getRoute(), e.getRequestSchema(), e.getResponseSchema(),
                    e.getResponseMode() != null ? e.getResponseMode().name() : null,
                    e.getScriptLanguage(), e.getScriptContent(), scenes));
        }
        TemplateDetailView result = new TemplateDetailView(
                t.getId(), t.getName(), t.getDescription(), t.getProtocol().name(),
                t.getCategory(), t.getVersion(), t.getHost(), t.getPort(),
                t.getScope().name(), t.getSource(), endpoints);
        return ApiResponse.ok(result);
    }

    @GetMapping("/{id}/export")
    @RequirePermission(Permission.TEMPLATE_VIEW)
    public ApiResponse<ServerTemplate> exportTemplate(@PathVariable Long id) {
        return ApiResponse.ok(templateService.exportTemplate(id));
    }

    @PostMapping("/{id}/instantiate")
    @RequirePermission(Permission.TEMPLATE_INSTANTIATE)
    public ApiResponse<InstantiateResultView> instantiate(@PathVariable Long id,
                                                          @Valid @RequestBody(required = false) InstantiateTemplateRequest request) {
        // 缺 workspaceId / 类型不符时返回 400 而非 NPE 500
        if (request == null || request.getWorkspaceId() == null) {
            throw new ServiceException(MockxErrorCodeEnum.WORKSPACE_REQUIRED);
        }
        Long serverId = templateService.instantiate(id, request.getWorkspaceId(), request.getServerName(), request.getPort());
        return ApiResponse.ok(new InstantiateResultView(serverId));
    }

    @PostMapping("/import")
    @RequirePermission(Permission.TEMPLATE_IMPORT)
    public ApiResponse<InstantiateResultView> importTemplate(@RequestBody ServerTemplate dto) {
        Long id = templateService.importTemplate(dto);
        return ApiResponse.ok(new InstantiateResultView(id));
    }

    @PostMapping("/from-server/{serverId}")
    @RequirePermission(Permission.TEMPLATE_IMPORT)
    public ApiResponse<InstantiateResultView> createFromServer(
            @PathVariable Long serverId,
            @Valid @RequestBody CreateTemplateFromServerRequest request) {
        return ApiResponse.ok(new InstantiateResultView(templateService.createFromServer(serverId, request)));
    }

    @DeleteMapping("/{id}")
    @RequirePermission(Permission.TEMPLATE_DELETE)
    public ApiResponse<Void> delete(@PathVariable Long id) {
        templateService.delete(id);
        return ApiResponse.ok();
    }

    private TemplateSummaryView toSummary(TemplateEntity t) {
        return new TemplateSummaryView(t.getId(), t.getName(), t.getDescription(),
                t.getProtocol().name(), t.getCategory(), t.getVersion(),
                t.getHost(), t.getPort(), t.getScope().name(), t.getSource());
    }
}
