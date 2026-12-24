package io.mockx.service.service;

import io.mockx.service.response.template.CreateTemplateFromServerResp;
import io.mockx.service.response.template.InstantiateTemplateResp;
import io.mockx.service.response.template.ImportTemplateResp;
import io.mockx.common.util.PageUtils;


import tools.jackson.core.type.TypeReference;
import io.mockx.common.web.PageResp;
import io.mockx.service.response.template.EndpointTemplate;
import io.mockx.service.request.template.CreateTemplateFromServerReq;
import io.mockx.service.response.template.PanelTemplate;
import io.mockx.service.response.template.SceneTemplate;
import io.mockx.service.response.template.ServerTemplate;
import io.mockx.service.response.template.TemplateEndpoint;
import io.mockx.service.response.template.TemplateScene;
import io.mockx.service.response.template.PageTemplateItem;
import io.mockx.service.response.template.GetTemplateResp;
import io.mockx.service.entity.EndpointEntity;
import io.mockx.service.entity.SceneEntity;
import io.mockx.service.entity.ServerEntity;
import io.mockx.service.entity.TemplateEndpointEntity;
import io.mockx.service.entity.TemplateEntity;
import io.mockx.service.entity.TemplateSceneEntity;
import io.mockx.service.entity.enums.ProtocolEnum;
import io.mockx.service.entity.enums.ResponseModeEnum;
import io.mockx.service.entity.enums.ServerStatusEnum;
import io.mockx.service.entity.enums.TemplateScopeEnum;
import io.mockx.service.entity.enums.TemplateSourceEnum;
import io.mockx.common.error.ServiceException;
import io.mockx.common.error.Asserts;
import io.mockx.service.repository.EndpointRepository;
import io.mockx.service.repository.SceneRepository;
import io.mockx.service.repository.ServerRepository;
import io.mockx.service.repository.TemplateEndpointRepository;
import io.mockx.service.repository.TemplateRepository;
import io.mockx.service.repository.TemplateSceneRepository;
import io.mockx.service.service.security.SecurityUtils;
import io.mockx.common.util.JsonUtils;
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
import java.util.stream.Collectors;

import java.util.ArrayList;
import io.mockx.service.exception.EndpointErrorCodeEnum;
import io.mockx.service.exception.ServerErrorCodeEnum;
import io.mockx.service.exception.TemplateErrorCodeEnum;
import io.mockx.service.service.TemplateInstantiationRequest;
import io.mockx.service.service.TemplatePageQuery;

import io.mockx.service.service.WorkspaceService;
@Service
public class TemplateService {


    private static final int DEFAULT_PORT = 8080;

    private static final String DEFAULT_HOST = "0.0.0.0";

    private static final int PREFERRED_PORT_SCAN_RANGE = 100;

    private static final int FALLBACK_PORT_SCAN_START = 9000;
    private static final int FALLBACK_PORT_SCAN_END = 10000;

    private static final int NAME_SUFFIX_LIMIT = 100;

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

    @Transactional(readOnly = true)
    public PageResp<PageTemplateItem> page(Integer page, Integer size, String keyword, ProtocolEnum protocol,
                                           String category, TemplateScopeEnum scope) {
        return page(new TemplatePageQuery(page, size, keyword, protocol, category, scope));
    }

    @Transactional(readOnly = true)
    public PageResp<PageTemplateItem> page(TemplatePageQuery query) {
        Pageable pageable = PageRequest.of(query.pageNumber() - 1, query.pageSize(),
                Sort.by(Sort.Order.asc("category"), Sort.Order.asc("name"), Sort.Order.asc("id")));
        ProtocolEnum protocolFilter = query.protocol();
        TemplateScopeEnum scopeFilter = query.scope();
        var result = templateRepository.findPage(
                Collections.singletonList(TemplateScopeEnum.SYSTEM.name()), TemplateScopeEnum.USER.name(),
                SecurityUtils.currentUserId(),
                StringUtils.trimToNull(query.keyword()),
                protocolFilter == null ? null : protocolFilter.name(),
                StringUtils.trimToNull(query.category()),
                scopeFilter == null ? null : scopeFilter.name(),
                pageable);
        return PageResp.of(result, this::toSummary);
    }

    PageTemplateItem toSummary(TemplateEntity t) {
        return new PageTemplateItem(t.getId(), t.getName(), t.getDescription(),
                t.getProtocol() == null ? null : t.getProtocol().name(), t.getCategory(), t.getVersion(),
                t.getHost(), t.getPort(), t.getScope() == null ? null : t.getScope().name(), t.getSource().name());
    }

    private ProtocolEnum parseProtocol(String protocol) {
        try {
            return ProtocolEnum.valueOf(protocol.trim().toUpperCase());
        } catch (IllegalArgumentException exception) {
            throw Asserts.fail(ServerErrorCodeEnum.PROTOCOL_NOT_SUPPORTED);
        }
    }

    public TemplateEntity getOrThrow(Long id) {
        TemplateEntity template = Asserts.notNull(templateRepository.findById(id).orElse(null),
                TemplateErrorCodeEnum.TEMPLATE_NOT_FOUND);
        Asserts.isTrue(template.getScope() != TemplateScopeEnum.USER
                        || SecurityUtils.currentUserId().equals(template.getUserId()),
                TemplateErrorCodeEnum.TEMPLATE_FORBIDDEN);
        return template;
    }

    @Transactional(readOnly = true)
    public GetTemplateResp detail(Long id) {
        TemplateEntity t = getOrThrow(id);
        List<TemplateEndpointEntity> endpoints = templateEndpointRepository.findTop200ByTemplateIdOrderBySortOrderAscIdAsc(id);
        Map<Long, List<TemplateSceneEntity>> scenesByEndpoint = new HashMap<>();
        if (!endpoints.isEmpty()) {
            List<Long> endpointIds = endpoints.stream().map(TemplateEndpointEntity::getId).collect(Collectors.toList());
            for (TemplateSceneEntity scene : templateSceneRepository.findByTemplateEndpointIdInOrderBySortOrderAscIdAsc(endpointIds)) {
                scenesByEndpoint.computeIfAbsent(scene.getTemplateEndpointId(), key -> new ArrayList<>()).add(scene);
            }
        }
        List<TemplateEndpoint> endpointViews = new ArrayList<>();
        for (TemplateEndpointEntity e : endpoints) {
            List<TemplateSceneEntity> scenes = scenesByEndpoint.getOrDefault(e.getId(), Collections.emptyList());
            List<TemplateScene> sceneViews = scenes.stream()
                    .map(s -> new TemplateScene(s.getId(), s.getName(), s.getSortOrder(),
                            s.getPriority(), s.getCondition(), s.getResponsePayload()))
                    .toList();
            endpointViews.add(new TemplateEndpoint(e.getId(), e.getName(), e.getSortOrder(),
                    e.getRoute(), e.getRequestSchema(), e.getResponseSchema(),
                    e.getResponseMode() == null ? null : e.getResponseMode().name(),
                    e.getScriptLanguage(), e.getScriptContent(), sceneViews));
        }
        PageTemplateItem summary = toSummary(t);
        return new GetTemplateResp(summary.getId(), summary.getName(), summary.getDescription(),
                summary.getProtocol(), summary.getCategory(), summary.getVersion(), summary.getHost(),
                summary.getPort(), summary.getScope(), summary.getSource(), endpointViews);
    }

    @Transactional(readOnly = true)
    public ServerTemplate exportTemplate(Long id) {
        TemplateEntity template = getOrThrow(id);
        List<TemplateEndpointEntity> endpoints = templateEndpointRepository.findTop200ByTemplateIdOrderBySortOrderAscIdAsc(id);
        Map<Long, List<TemplateSceneEntity>> scenesByEndpoint = new HashMap<>();
        if (!endpoints.isEmpty()) {
            List<Long> endpointIds = endpoints.stream().map(TemplateEndpointEntity::getId).collect(Collectors.toList());
            for (TemplateSceneEntity scene : templateSceneRepository.findByTemplateEndpointIdInOrderBySortOrderAscIdAsc(endpointIds)) {
                scenesByEndpoint.computeIfAbsent(scene.getTemplateEndpointId(), key -> new ArrayList<>()).add(scene);
            }
        }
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
            for (TemplateSceneEntity entityScene : scenesByEndpoint.getOrDefault(entity.getId(), Collections.emptyList())) {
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
    public InstantiateTemplateResp instantiate(Long templateId, Long workspaceId, String serverName, Integer portHint) {
        return instantiate(new TemplateInstantiationRequest(templateId, workspaceId, serverName, portHint));
    }

    @Transactional
    public InstantiateTemplateResp instantiate(TemplateInstantiationRequest request) {
        workspaceService.requireWrite(request.workspaceId());
        TemplateEntity template = getOrThrow(request.templateId());
        List<TemplateEndpointEntity> tmplEndpoints = templateEndpointRepository
                .findByTemplateIdOrderBySortOrderAscIdAsc(request.templateId());
        Map<Long, List<TemplateSceneEntity>> scenesByEndpoint = templateScenesByEndpoint(tmplEndpoints);

        String name = resolveServerName(request.workspaceId(),
                request.serverName() != null && !request.serverName().trim().isEmpty()
                        ? request.serverName().trim() : template.getName());
        int port = resolvePort(request.port() != null ? request.port()
                : (template.getPort() != null ? template.getPort() : DEFAULT_PORT));

        ServerEntity server = newServerFromTemplate(template, request.workspaceId(), name, port);
        serverRepository.save(server);

        for (TemplateEndpointEntity te : tmplEndpoints) {
            EndpointEntity endpoint = newEndpointFromTemplate(server, te);
            endpointRepository.save(endpoint);
            for (TemplateSceneEntity ts : scenesByEndpoint.getOrDefault(te.getId(), Collections.emptyList())) {
                sceneRepository.save(newSceneFromTemplate(endpoint, ts));
            }
        }
        return new InstantiateTemplateResp(server.getId());
    }

    private Map<Long, List<TemplateSceneEntity>> templateScenesByEndpoint(List<TemplateEndpointEntity> endpoints) {
        Map<Long, List<TemplateSceneEntity>> scenesByEndpoint = new HashMap<>();
        if (endpoints.isEmpty()) {
            return scenesByEndpoint;
        }
        List<Long> endpointIds = endpoints.stream().map(TemplateEndpointEntity::getId).collect(Collectors.toList());
        for (TemplateSceneEntity scene : templateSceneRepository.findByTemplateEndpointIdInOrderBySortOrderAscIdAsc(endpointIds)) {
            scenesByEndpoint.computeIfAbsent(scene.getTemplateEndpointId(), key -> new ArrayList<>()).add(scene);
        }
        return scenesByEndpoint;
    }

    private ServerEntity newServerFromTemplate(TemplateEntity template, Long workspaceId, String name, int port) {
        ServerEntity server = new ServerEntity();
        server.setName(name);
        server.setProtocol(template.getProtocol());
        server.setHost(template.getHost() != null ? template.getHost() : DEFAULT_HOST);
        server.setPort(port);
        server.setTlsEnabled(false);
        server.setStatus(ServerStatusEnum.STOPPED);
        server.setWorkspaceId(workspaceId);
        server.setSourceTemplateId(template.getId());
        server.setPanelsJson(template.getPanelsJson());
        return server;
    }

    private EndpointEntity newEndpointFromTemplate(ServerEntity server, TemplateEndpointEntity te) {
        EndpointEntity endpoint = new EndpointEntity();
        endpoint.setServerId(server.getId());
        endpoint.setName(te.getName());
        endpoint.setRoute(te.getRoute());
        endpoint.setRequestSchema(te.getRequestSchema());
        endpoint.setResponseSchema(te.getResponseSchema());
        ResponseModeEnum mode = te.getResponseMode() == null ? ResponseModeEnum.SCENE : te.getResponseMode();
        endpoint.setResponseMode(mode);
        endpoint.setScriptLanguage(mode == ResponseModeEnum.SCRIPT ? te.getScriptLanguage() : null);
        endpoint.setScriptContent(mode == ResponseModeEnum.SCRIPT ? te.getScriptContent() : null);
        return endpoint;
    }

    private SceneEntity newSceneFromTemplate(EndpointEntity endpoint, TemplateSceneEntity ts) {
        SceneEntity scene = new SceneEntity();
        scene.setEndpointId(endpoint.getId());
        scene.setName(ts.getName());
        scene.setPriority(ts.getPriority());
        scene.setCondition(ts.getCondition());
        scene.setResponsePayload(ts.getResponsePayload());
        return scene;
    }

    @Transactional
    public ImportTemplateResp importTemplate(ServerTemplate dto) {
        return new ImportTemplateResp(doImportTemplate(dto));
    }

    private Long doImportTemplate(ServerTemplate dto) {
        Long userId = SecurityUtils.currentUserId();
        TemplateEntity existed = templateRepository.findByNameAndScopeAndUserId(dto.getName().trim(), TemplateScopeEnum.USER, userId).orElse(null);
        TemplateEntity t = existed != null ? existed : new TemplateEntity();
        t.setName(dto.getName().trim());
        t.setDescription(dto.getDescription());
        t.setProtocol(parseProtocol(dto.getProtocol()));
        t.setCategory(dto.getCategory());
        t.setVersion(dto.getVersion());
        t.setHost(dto.getHost());
        t.setPort(dto.getPort());
        t.setScope(TemplateScopeEnum.USER);
        t.setUserId(userId);
        t.setSource(TemplateSourceEnum.IMPORTED);
        t.setPanelsJson(serializePanels(dto));
        templateRepository.save(t);
        replaceEndpoints(t, dto);
        return t.getId();
    }

    @Transactional
    public CreateTemplateFromServerResp createFromServer(Long serverId, CreateTemplateFromServerReq request) {
        ServerEntity server = Asserts.notNull(serverRepository.findById(serverId).orElse(null),
                ServerErrorCodeEnum.SERVER_NOT_FOUND);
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
        appendServerEndpoints(template, serverId);
        Long templateId = doImportTemplate(template);
        TemplateEntity saved = getOrThrow(templateId);
        saved.setSource(TemplateSourceEnum.SERVER);
        templateRepository.save(saved);
        return new CreateTemplateFromServerResp(templateId);
    }

    private void appendServerEndpoints(ServerTemplate template, long serverId) {
        List<EndpointEntity> endpoints = endpointRepository.findByServerIdOrderByIdDesc(serverId);
        Map<Long, List<SceneEntity>> scenesByEndpoint = new HashMap<>();
        if (!endpoints.isEmpty()) {
            List<Long> endpointIds = endpoints.stream().map(EndpointEntity::getId).collect(Collectors.toList());
            for (SceneEntity scene : sceneRepository.findByEndpointIdInOrderByIdAsc(endpointIds)) {
                scenesByEndpoint.computeIfAbsent(scene.getEndpointId(), key -> new ArrayList<>()).add(scene);
            }
        }
        int endpointOrder = 0;
        for (EndpointEntity endpointEntity : endpoints) {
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
            for (SceneEntity sceneEntity : scenesByEndpoint.getOrDefault(endpointEntity.getId(), Collections.emptyList())) {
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
    }

    /** 重命名：SYSTEM 内置不可变（快照语义由重新沉淀/导入覆盖）；USER 仅所有者；WORKSPACE 沿用读守卫 */
    @Transactional
    public void rename(Long id, String name) {
        TemplateEntity t = getOrThrow(id);
        Asserts.isTrue(t.getScope() != TemplateScopeEnum.SYSTEM, TemplateErrorCodeEnum.TEMPLATE_IMMUTABLE);
        t.setName(name.trim());
        templateRepository.save(t);
    }

    @Transactional
    public void delete(Long id) {
        TemplateEntity t = getOrThrow(id);
        Asserts.isTrue(t.getScope() != TemplateScopeEnum.SYSTEM, TemplateErrorCodeEnum.SYSTEM_TEMPLATE_CANNOT_DELETE);
        Asserts.isTrue(t.getScope() != TemplateScopeEnum.USER || SecurityUtils.currentUserId().equals(t.getUserId()),
                TemplateErrorCodeEnum.TEMPLATE_FORBIDDEN);
        List<Long> endpointIds = templateEndpointRepository.findByTemplateIdOrderBySortOrderAscIdAsc(id).stream()
                .map(TemplateEndpointEntity::getId).toList();
        if (!endpointIds.isEmpty()) {
            templateSceneRepository.deleteByTemplateEndpointIdIn(endpointIds);
        }
        templateEndpointRepository.deleteByTemplateId(id);
        templateRepository.delete(t);
    }

    @Transactional
    public void upsertBuiltin(ServerTemplate dto) {
        TemplateEntity existed = templateRepository.findByNameAndScope(dto.getName(), TemplateScopeEnum.SYSTEM).orElse(null);
        TemplateEntity t = existed != null ? existed : new TemplateEntity();
        t.setName(dto.getName());
        t.setDescription(dto.getDescription());
        t.setProtocol(parseProtocol(dto.getProtocol()));
        t.setCategory(dto.getCategory());
        t.setVersion(dto.getVersion());
        t.setHost(dto.getHost());
        t.setPort(dto.getPort());
        t.setScope(TemplateScopeEnum.SYSTEM);
        t.setSource(TemplateSourceEnum.BUILTIN);
        t.setPanelsJson(serializePanels(dto));
        templateRepository.save(t);
        replaceEndpoints(t, dto);
    }

    private void replaceEndpoints(TemplateEntity t, ServerTemplate dto) {
        List<Long> existingIds = templateEndpointRepository.findByTemplateIdOrderBySortOrderAscIdAsc(t.getId()).stream()
                .map(TemplateEndpointEntity::getId).toList();
        if (!existingIds.isEmpty()) {
            templateSceneRepository.deleteByTemplateEndpointIdIn(existingIds);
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
            ResponseModeEnum mode = parseResponseMode(de.getResponseMode());
            e.setResponseMode(mode);
            e.setScriptLanguage(mode == ResponseModeEnum.SCRIPT ? de.getScriptLanguage() : null);
            e.setScriptContent(mode == ResponseModeEnum.SCRIPT ? de.getScriptContent() : null);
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

    private ResponseModeEnum parseResponseMode(String responseMode) {
        if (responseMode == null || responseMode.isBlank()) {
            return ResponseModeEnum.SCENE;
        }
        try {
            return ResponseModeEnum.valueOf(responseMode);
        } catch (IllegalArgumentException e) {
            throw Asserts.fail(EndpointErrorCodeEnum.RESPONSE_MODE_INVALID);
        }
    }

    private String resolveServerName(Long workspaceId, String base) {
        if (serverRepository.countByUserIdAndName(workspaceId, base, null) == 0) {
            return base;
        }
        for (int i = 2; i < NAME_SUFFIX_LIMIT; i++) {
            String candidate = base + " (" + i + ")";
            if (serverRepository.countByUserIdAndName(workspaceId, candidate, null) == 0) {
                return candidate;
            }
        }
        return base + " " + System.currentTimeMillis();
    }

    private int resolvePort(int preferred) {
        java.util.Set<Integer> occupied = serverRepository.findOccupiedPortsInRange(preferred, preferred + PREFERRED_PORT_SCAN_RANGE);
        for (int p = preferred; p < preferred + PREFERRED_PORT_SCAN_RANGE; p++) {
            if (!occupied.contains(p)) {
                return p;
            }
        }
        occupied = serverRepository.findOccupiedPortsInRange(FALLBACK_PORT_SCAN_START, FALLBACK_PORT_SCAN_END);
        for (int p = FALLBACK_PORT_SCAN_START; p < FALLBACK_PORT_SCAN_END; p++) {
            if (!occupied.contains(p)) {
                return p;
            }
        }
        throw Asserts.fail(ServerErrorCodeEnum.PORT_IN_USE);
    }

    private String serializePanels(ServerTemplate dto) {
        if (dto == null || dto.getPanels() == null || dto.getPanels().isEmpty()) {
            return null;
        }
        return JsonUtils.write(dto.getPanels());
    }
}
