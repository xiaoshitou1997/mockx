package io.mockx.service.service;
import io.mockx.common.error.Asserts;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import io.mockx.service.response.server.GetServerManagementResp;
import io.mockx.service.response.server.ServerSummary;
import io.mockx.service.response.requestlog.PageRequestLogItem;
import io.mockx.service.entity.ServerEntity;
import io.mockx.common.error.ServiceException;
import io.mockx.service.service.protocol.ProtocolServer;
import io.mockx.service.repository.ServerRepository;
import io.mockx.service.service.protocol.cache.ServerCacheRegistry;
import io.mockx.service.service.protocol.store.ServerStoreRegistry;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.context.MessageSource;
import io.mockx.service.exception.ServerErrorCodeEnum;
import io.mockx.service.service.protocol.cache.ServerCacheRegistry;

import io.mockx.service.service.RequestLogService;
import io.mockx.service.service.ServerManager;
import io.mockx.service.service.ServerService;
import io.mockx.service.service.protocol.store.ServerStoreRegistry;
@Service
public class ManagementService {

    private static final Logger log = LoggerFactory.getLogger(ManagementService.class);

    private final MessageSource messageSource;

    private final JsonMapper mapper;
    private final ServerRepository serverRepository;
    private final ServerCacheRegistry serverCacheRegistry;
    private final ServerStoreRegistry serverStoreRegistry;
    private final RequestLogService requestLogService;
    private final ServerService serverService;
    private final ServerManager serverManager;

    public ManagementService(ServerRepository serverRepository,
                             ServerCacheRegistry serverCacheRegistry,
                             ServerStoreRegistry serverStoreRegistry,
                             RequestLogService requestLogService,
                             ServerService serverService,
                             ServerManager serverManager,
                             MessageSource messageSource,
                             JsonMapper jsonMapper) {
        this.serverRepository = serverRepository;
        this.serverCacheRegistry = serverCacheRegistry;
        this.serverStoreRegistry = serverStoreRegistry;
        this.requestLogService = requestLogService;
        this.serverService = serverService;
        this.serverManager = serverManager;
        this.messageSource = messageSource;
        this.mapper = jsonMapper;
    }

    public GetServerManagementResp getOverview(long serverId, int logLimit) {
        ServerEntity server = serverService == null
                ? serverRepository.findById(serverId).orElseThrow(() -> Asserts.fail(ServerErrorCodeEnum.SERVER_NOT_FOUND))
                : serverService.getOrThrow(serverId);

        ServerSummary serverView = new ServerSummary(
                server.getId(), server.getName(), server.getProtocol().name(),
                server.getHost(), server.getPort(), server.getStatus().name(),
                server.getSourceTemplateId());

        List<PageRequestLogItem> recent = requestLogService.listRecent(serverId, logLimit);
        List<Map<String, Object>> sessions = sessionsSnapshot(serverId);
        List<Map<String, Object>> panels = parsePanels(server.getPanelsJson());
        if (panels.isEmpty() && !sessions.isEmpty()) {
            panels = Collections.singletonList(defaultSessionsPanel());
        }

        return new GetServerManagementResp(
                serverView,
                serverCacheRegistry.snapshot(serverId),
                serverStoreRegistry.snapshotAll(serverId, 100),
                panels,
                recent,
                sessions);
    }

    private List<Map<String, Object>> sessionsSnapshot(long serverId) {
        if (serverManager == null) {
            return Collections.emptyList();
        }
        ProtocolServer running = serverManager.get(serverId);
        return running == null ? Collections.emptyList() : running.sessionsSnapshot();
    }

    private Map<String, Object> defaultSessionsPanel() {
        Map<String, Object> panel = new LinkedHashMap<>();
        panel.put("title", messageSource == null ? "ui.panel.runtime.sessions.label"
                : messageSource.getMessage("ui.panel.runtime.sessions.label", null, LocaleContextHolder.getLocale()));
        panel.put("type", "table");
        Map<String, Object> source = new LinkedHashMap<>();
        source.put("type", "sessions");
        panel.put("source", source);
        return panel;
    }

    private List<Map<String, Object>> parsePanels(String json) {
        if (StringUtils.isBlank(json)) {
            return Collections.emptyList();
        }
        try {
            return mapper.readValue(json, new TypeReference<List<Map<String, Object>>>() {
            });
        } catch (Exception e) {
            log.error("Server panel configuration could not be parsed", e);
            throw Asserts.fail(ServerErrorCodeEnum.MANAGEMENT_PANELS_INVALID);
        }
    }
}
