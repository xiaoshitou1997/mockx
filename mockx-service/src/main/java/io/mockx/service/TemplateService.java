package io.mockx.service;

import io.mockx.common.error.CommonErrorCodeEnum;

import com.fasterxml.jackson.core.type.TypeReference;
import io.mockx.common.web.Page;
import io.mockx.dto.template.EndpointTemplate;
import io.mockx.dto.template.CreateTemplateFromServerRequest;
import io.mockx.dto.template.PanelTemplate;
import io.mockx.dto.template.SceneTemplate;
import io.mockx.dto.template.ServerTemplate;
import io.mockx.dto.template.TemplateDetailEndpointView;
import io.mockx.dto.template.TemplateDetailSceneView;
import io.mockx.dto.template.TemplateSummaryView;
import io.mockx.dto.template.TemplateView;
import io.mockx.entity.EndpointEntity;
import io.mockx.entity.SceneEntity;
import io.mockx.entity.ServerEntity;
import io.mockx.entity.TemplateEndpointEntity;
import io.mockx.entity.TemplateEntity;
import io.mockx.entity.TemplateSceneEntity;
import io.mockx.enums.Protocol;
import io.mockx.enums.ResponseMode;
import io.mockx.enums.ServerStatus;
import io.mockx.enums.TemplateScope;
import io.mockx.common.error.ServiceException;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.repository.EndpointRepository;
import io.mockx.repository.SceneRepository;
import io.mockx.repository.ServerRepository;
import io.mockx.repository.TemplateEndpointRepository;
import io.mockx.repository.TemplateRepository;
import io.mockx.repository.TemplateSceneRepository;
import io.mockx.security.SecurityUtils;
import io.mockx.util.JsonUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class TemplateService {

    private static final long MAX_PAGE_SIZE = 100;

    private final TemplateRepository templateRepository;
    private final TemplateEndpointRepository templateEndpointRepository;
    private final TemplateSceneRepository templateSceneRepository;
    private final ServerRepository serverRepository;
    private final EndpointRepository endpointRepository;
    private final SceneRepository sceneRepository;
    private final WorkspaceService workspaceService;

    public TemplateService(TemplateRepository templateRepository,
                           TemplateEndpointRepository templateEndpointRepository,
                           TemplateSceneRepository templateSceneRepository,
                           ServerRepository serverRepository,
                           EndpointRepository endpointRepository,
                           SceneRepository sceneRepository,
                           WorkspaceService workspaceService) {
        this.templateRepository = templateRepository;
        this.templateEndpointRepository = templateEndpointRepository;
        this.templateSceneRepository = templateSceneRepository;
        this.serverRepository = serverRepository;
        this.endpointRepository = endpointRepository;
        this.sceneRepository = sceneRepository;
        this.workspaceService = workspaceService;
    }

    // readOnly 事务：纯读路径，声明只读语义（大文本列已走 LONGVARCHAR，无 oid 读取约束）
    @Transactional(readOnly = true)
    public Page<TemplateSummaryView> page(long page, long size, String keyword, String protocol,
                                           String category, String scope) {
        long normalizedPage = Math.max(1, page);
        long normalizedSize = Math.min(MAX_PAGE_SIZE, Math.max(1, size));
        Pageable pageable = PageRequest.of((int) (normalizedPage - 1), (int) normalizedSize,
                Sort.by(Sort.Order.asc("category"), Sort.Order.asc("name"), Sort.Order.asc("id")));
        Protocol protocolFilter = parseProtocol(protocol);
        TemplateScope scopeFilter = parseScope(scope);
        var result = templateRepository.findPage(
                Collections.singletonList(TemplateScope.SYSTEM), TemplateScope.USER,
                SecurityUtils.isAdmin() ? null : SecurityUtils.currentUserId(),
                StringUtils.trimToNull(keyword), protocolFilter, StringUtils.trimToNull(category),
                scopeFilter, pageable);
        List<TemplateSummaryView> rows = result.getContent().stream().map(this::toSummary).toList();
        return new Page<>(rows, result.getTotalElements());
    }

    /** 实体 → 摘要载体：持久层 Entity 不出 Service 边界（编码规范条款 6）。 */
    TemplateSummaryView toSummary(TemplateEntity t) {
        return new TemplateSummaryView(t.getId(), t.getName(), t.getDescription(),
                t.getProtocol() == null ? null : t.getProtocol().name(), t.getCategory(), t.getVersion(),
                t.getHost(), t.getPort(), t.getScope() == null ? null : t.getScope().name(), t.getSource());
    }

    private Protocol parseProtocol(String protocol) {
        if (StringUtils.isBlank(protocol)) {
            return null;
        }
        try {
            return Protocol.valueOf(protocol.trim().toUpperCase());
        } catch (IllegalArgumentException exception) {
            throw new ServiceException(CommonErrorCodeEnum.COMMON_PARAM_INVALID);
        }
    }

    private TemplateScope parseScope(String scope) {
        if (StringUtils.isBlank(scope)) {
            return null;
        }
        try {
            return TemplateScope.valueOf(scope.trim().toUpperCase());
        } catch (IllegalArgumentException exception) {
            throw new ServiceException(CommonErrorCodeEnum.COMMON_PARAM_INVALID);
        }
    }

    public TemplateEntity getOrThrow(Long id) {
        return templateRepository.findById(id)
                .orElseThrow(() -> new ServiceException(MockxErrorCodeEnum.TEMPLATE_NOT_FOUND));
    }

    @Transactional(readOnly = true)
    public TemplateView detail(Long id) {
        TemplateEntity t = getOrThrow(id);
        List<TemplateEndpointEntity> endpoints = templateEndpointRepository.findByTemplateIdOrderBySortOrderAscIdAsc(id);
        List<TemplateDetailEndpointView> endpointViews = new java.util.ArrayList<>();
        for (TemplateEndpointEntity e : endpoints) {
            List<TemplateSceneEntity> scenes = templateSceneRepository.findByTemplateEndpointIdOrderBySortOrderAscIdAsc(e.getId());
            List<TemplateDetailSceneView> sceneViews = scenes.stream()
                    .map(s -> new TemplateDetailSceneView(s.getId(), s.getName(), s.getSortOrder(),
                            s.getPriority(), s.getCondition(), s.getResponsePayload()))
                    .toList();
            endpointViews.add(new TemplateDetailEndpointView(e.getId(), e.getName(), e.getSortOrder(),
                    e.getRoute(), e.getRequestSchema(), e.getResponseSchema(),
                    e.getResponseMode() == null ? null : e.getResponseMode().name(),
                    e.getScriptLanguage(), e.getScriptContent(), sceneViews));
        }
        return new TemplateView(toSummary(t), endpointViews);
    }

    @Transactional(readOnly = true)
    public ServerTemplate exportTemplate(Long id) {
        TemplateEntity template = getOrThrow(id);
        List<TemplateEndpointEntity> endpoints = templateEndpointRepository.findByTemplateIdOrderBySortOrderAscIdAsc(id);
        ServerTemplate result = new ServerTemplate();
        result.setName(template.getName());
        result.setDescription(template.getDescription());
        result.setProtocol(template.getProtocol().name());
        result.setCategory(template.getCategory());
        result.setVersion(template.getVersion());
        result.setHost(template.getHost());
        result.setPort(template.getPort());
        for (TemplateEndpointEntity entity : endpoints) {
            EndpointTemplate endpoint = new EndpointTemplate();
            endpoint.setName(entity.getName());
            endpoint.setSortOrder(entity.getSortOrder());
            endpoint.setRoute(entity.getRoute());
            endpoint.setRequestSchema(entity.getRequestSchema());
            endpoint.setResponseSchema(entity.getResponseSchema());
            endpoint.setResponseMode(entity.getResponseMode() == null ? null : entity.getResponseMode().name());
            endpoint.setScriptLanguage(entity.getScriptLanguage());
            endpoint.setScriptContent(entity.getScriptContent());
            List<TemplateSceneEntity> scenes = templateSceneRepository
                    .findByTemplateEndpointIdOrderBySortOrderAscIdAsc(entity.getId());
            for (TemplateSceneEntity entityScene : scenes) {
                SceneTemplate scene = new SceneTemplate();
                scene.setName(entityScene.getName());
                scene.setSortOrder(entityScene.getSortOrder());
                scene.setPriority(entityScene.getPriority());
                scene.setCondition(entityScene.getCondition());
                scene.setResponsePayload(entityScene.getResponsePayload());
                endpoint.getScenes().add(scene);
            }
            result.getEndpoints().add(endpoint);
        }
        List<PanelTemplate> panels = JsonUtils.read(template.getPanelsJson(),
                new TypeReference<List<PanelTemplate>>() { });
        result.setPanels(panels == null ? Collections.emptyList() : panels);
        return result;
    }

    @Transactional
    public Long instantiate(Long templateId, Long workspaceId, String serverName, Integer portHint) {
        workspaceService.requireWrite(workspaceId);
        TemplateEntity template = getOrThrow(templateId);
        List<TemplateEndpointEntity> tmplEndpoints = templateEndpointRepository.findByTemplateIdOrderBySortOrderAscIdAsc(templateId);
        Map<Long, List<TemplateSceneEntity>> scenesByEndpoint = new HashMap<>();
        for (TemplateEndpointEntity e : tmplEndpoints) {
            scenesByEndpoint.put(e.getId(), templateSceneRepository.findByTemplateEndpointIdOrderBySortOrderAscIdAsc(e.getId()));
        }

        String name = resolveServerName(workspaceId, serverName != null && !serverName.trim().isEmpty() ? serverName.trim() : template.getName());
        int port = resolvePort(portHint != null ? portHint : (template.getPort() != null ? template.getPort() : 8080));

        ServerEntity server = new ServerEntity();
        server.setName(name);
        server.setProtocol(template.getProtocol());
        server.setHost(template.getHost() != null ? template.getHost() : "0.0.0.0");
        server.setPort(port);
        server.setTlsEnabled(false);
        server.setStatus(ServerStatus.STOPPED);
        server.setUserId(SecurityUtils.currentUserId());
        server.setWorkspaceId(workspaceId);
        server.setSourceTemplateId(templateId);
        server.setPanelsJson(template.getPanelsJson());
        serverRepository.save(server);

        for (TemplateEndpointEntity te : tmplEndpoints) {
            EndpointEntity endpoint = new EndpointEntity();
            endpoint.setServerId(server.getId());
            endpoint.setName(te.getName());
            endpoint.setRoute(te.getRoute());
            endpoint.setRequestSchema(te.getRequestSchema());
            endpoint.setResponseSchema(te.getResponseSchema());
            ResponseMode mode = te.getResponseMode() == null ? ResponseMode.SCENE : te.getResponseMode();
            endpoint.setResponseMode(mode);
            endpoint.setScriptLanguage(mode == ResponseMode.SCRIPT ? te.getScriptLanguage() : null);
            endpoint.setScriptContent(mode == ResponseMode.SCRIPT ? te.getScriptContent() : null);
            endpointRepository.save(endpoint);

            for (TemplateSceneEntity ts : scenesByEndpoint.getOrDefault(te.getId(), Collections.emptyList())) {
                SceneEntity scene = new SceneEntity();
                scene.setEndpointId(endpoint.getId());
                scene.setName(ts.getName());
                scene.setPriority(ts.getPriority());
                scene.setCondition(ts.getCondition());
                scene.setResponsePayload(ts.getResponsePayload());
                sceneRepository.save(scene);
            }
        }
        return server.getId();
    }

    @Transactional
    public Long importTemplate(ServerTemplate dto) {
        // 畸形导入前置校验（对齐 ServerService.importConfig 的 400/40000 先例）：缺名/缺协议直插 DB
        // 会触发非空约束、变成未处理 500
        if (dto == null || StringUtils.isBlank(dto.getName())) {
            throw new ServiceException(CommonErrorCodeEnum.COMMON_PARAM_INVALID);
        }
        if (StringUtils.isBlank(dto.getProtocol())) {
            throw new ServiceException(CommonErrorCodeEnum.COMMON_PARAM_INVALID);
        }
        Long userId = SecurityUtils.currentUserId();
        TemplateEntity existed = templateRepository.findByNameAndScope(dto.getName().trim(), TemplateScope.USER).orElse(null);
        TemplateEntity t = existed != null ? existed : new TemplateEntity();
        t.setName(dto.getName().trim());
        t.setDescription(dto.getDescription());
        t.setProtocol(parseProtocol(dto.getProtocol()));
        t.setCategory(dto.getCategory());
        t.setVersion(dto.getVersion());
        t.setHost(dto.getHost());
        t.setPort(dto.getPort());
        t.setScope(TemplateScope.USER);
        t.setUserId(userId);
        t.setSource("IMPORTED");
        t.setPanelsJson(serializePanels(dto));
        templateRepository.save(t);
        replaceEndpoints(t, dto);
        return t.getId();
    }

    @Transactional
    public Long createFromServer(Long serverId, CreateTemplateFromServerRequest request) {
        ServerEntity server = serverRepository.findById(serverId)
                .orElseThrow(() -> new ServiceException(MockxErrorCodeEnum.SERVER_NOT_FOUND));
        // 2026-09-20 裁决：admin 为纯管理角色（TEMPLATE_IMPORT 权限已在控制器拦截，admin 不会到达此处）；
        // 保持原 requireRead 语义
        workspaceService.requireRead(server.getWorkspaceId());
        ServerTemplate template = new ServerTemplate();
        template.setName(request.getName().trim());
        template.setDescription(request.getDescription());
        template.setCategory(request.getCategory());
        template.setVersion(request.getVersion());
        template.setProtocol(server.getProtocol().name());
        template.setHost(server.getHost());
        template.setPort(server.getPort());
        List<PanelTemplate> panels = JsonUtils.read(server.getPanelsJson(),
                new TypeReference<List<PanelTemplate>>() { });
        template.setPanels(panels == null ? Collections.emptyList() : panels);
        int endpointOrder = 0;
        for (EndpointEntity endpointEntity : endpointRepository.findByServerIdOrderByIdDesc(serverId)) {
            EndpointTemplate endpoint = new EndpointTemplate();
            endpoint.setName(endpointEntity.getName());
            endpoint.setSortOrder(endpointOrder++);
            endpoint.setRoute(endpointEntity.getRoute());
            endpoint.setRequestSchema(endpointEntity.getRequestSchema());
            endpoint.setResponseSchema(endpointEntity.getResponseSchema());
            endpoint.setResponseMode(endpointEntity.getResponseMode().name());
            endpoint.setScriptLanguage(endpointEntity.getScriptLanguage());
            endpoint.setScriptContent(endpointEntity.getScriptContent());
            int sceneOrder = 0;
            for (SceneEntity sceneEntity : sceneRepository.findByEndpointIdOrderByIdAsc(endpointEntity.getId())) {
                SceneTemplate scene = new SceneTemplate();
                scene.setName(sceneEntity.getName());
                scene.setSortOrder(sceneOrder++);
                scene.setPriority(sceneEntity.getPriority());
                scene.setCondition(sceneEntity.getCondition());
                scene.setResponsePayload(sceneEntity.getResponsePayload());
                endpoint.getScenes().add(scene);
            }
            template.getEndpoints().add(endpoint);
        }
        Long templateId = importTemplate(template);
        TemplateEntity saved = getOrThrow(templateId);
        saved.setSource("SERVER");
        templateRepository.save(saved);
        return templateId;
    }

    @Transactional
    public void delete(Long id) {
        TemplateEntity t = getOrThrow(id);
        if (t.getScope() == TemplateScope.SYSTEM) {
            throw new ServiceException(MockxErrorCodeEnum.SYSTEM_TEMPLATE_CANNOT_DELETE);
        }
        if (t.getScope() == TemplateScope.USER && !SecurityUtils.currentUserId().equals(t.getUserId())) {
            // 2026-09-20 裁决：admin 不再代删他人模板，仅模板所有者可删
            throw new ServiceException(MockxErrorCodeEnum.TEMPLATE_FORBIDDEN);
        }
        List<TemplateEndpointEntity> endpoints = templateEndpointRepository.findByTemplateIdOrderBySortOrderAscIdAsc(id);
        for (TemplateEndpointEntity e : endpoints) {
            templateSceneRepository.deleteByTemplateEndpointId(e.getId());
        }
        templateEndpointRepository.deleteByTemplateId(id);
        templateRepository.delete(t);
    }

    /**
     * 内置 seed 使用：按 name + SYSTEM upsert（覆盖式更新）。
     */
    @Transactional
    public void upsertBuiltin(ServerTemplate dto) {
        TemplateEntity existed = templateRepository.findByNameAndScope(dto.getName(), TemplateScope.SYSTEM).orElse(null);
        TemplateEntity t = existed != null ? existed : new TemplateEntity();
        t.setName(dto.getName());
        t.setDescription(dto.getDescription());
        t.setProtocol(parseProtocol(dto.getProtocol()));
        t.setCategory(dto.getCategory());
        t.setVersion(dto.getVersion());
        t.setHost(dto.getHost());
        t.setPort(dto.getPort());
        t.setScope(TemplateScope.SYSTEM);
        t.setSource("BUILTIN");
        t.setPanelsJson(serializePanels(dto));
        templateRepository.save(t);
        replaceEndpoints(t, dto);
    }

    private void replaceEndpoints(TemplateEntity t, ServerTemplate dto) {
        for (TemplateEndpointEntity e : templateEndpointRepository.findByTemplateIdOrderBySortOrderAscIdAsc(t.getId())) {
            templateSceneRepository.deleteByTemplateEndpointId(e.getId());
        }
        templateEndpointRepository.deleteByTemplateId(t.getId());
        int order = 0;
        for (EndpointTemplate de : dto.getEndpoints() == null ? Collections.<EndpointTemplate>emptyList() : dto.getEndpoints()) {
            TemplateEndpointEntity e = new TemplateEndpointEntity();
            e.setTemplateId(t.getId());
            e.setName(de.getName());
            e.setSortOrder(de.getSortOrder() != null ? de.getSortOrder() : order++);
            e.setRoute(de.getRoute());
            e.setRequestSchema(de.getRequestSchema());
            e.setResponseSchema(de.getResponseSchema());
            ResponseMode mode = de.getResponseMode() == null ? ResponseMode.SCENE : ResponseMode.valueOf(de.getResponseMode());
            e.setResponseMode(mode);
            e.setScriptLanguage(mode == ResponseMode.SCRIPT ? de.getScriptLanguage() : null);
            e.setScriptContent(mode == ResponseMode.SCRIPT ? de.getScriptContent() : null);
            templateEndpointRepository.save(e);
            int sceneOrder = 0;
            for (SceneTemplate ds : de.getScenes() == null ? Collections.<SceneTemplate>emptyList() : de.getScenes()) {
                TemplateSceneEntity s = new TemplateSceneEntity();
                s.setTemplateEndpointId(e.getId());
                s.setName(ds.getName());
                s.setSortOrder(ds.getSortOrder() != null ? ds.getSortOrder() : sceneOrder++);
                s.setPriority(ds.getPriority() == null ? 0 : ds.getPriority());
                s.setCondition(ds.getCondition());
                s.setResponsePayload(ds.getResponsePayload());
                templateSceneRepository.save(s);
            }
        }
    }

    private String resolveServerName(Long workspaceId, String base) {
        if (serverRepository.countByUserIdAndName(workspaceId, base, null) == 0) return base;
        for (int i = 2; i < 100; i++) {
            String candidate = base + " (" + i + ")";
            if (serverRepository.countByUserIdAndName(workspaceId, candidate, null) == 0) return candidate;
        }
        return base + " " + System.currentTimeMillis();
    }

    private int resolvePort(int preferred) {
        for (int p = preferred; p < preferred + 100; p++) {
            if (serverRepository.countByPort(p, null) == 0) return p;
        }
        for (int p = 9000; p < 10000; p++) {
            if (serverRepository.countByPort(p, null) == 0) return p;
        }
        throw new ServiceException(MockxErrorCodeEnum.PORT_IN_USE);
    }

    private String serializePanels(ServerTemplate dto) {
        if (dto == null || dto.getPanels() == null || dto.getPanels().isEmpty()) return null;
        return JsonUtils.write(dto.getPanels());
    }
}
