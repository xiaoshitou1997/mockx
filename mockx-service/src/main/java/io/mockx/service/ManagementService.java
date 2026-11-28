package io.mockx.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.mockx.dto.server.ManagementOverviewView;
import io.mockx.dto.server.ServerSummaryView;
import io.mockx.dto.requestlog.RequestLogView;
import io.mockx.entity.ServerEntity;
import io.mockx.common.error.ServiceException;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.protocol.ProtocolServer;
import io.mockx.repository.ServerRepository;
import io.mockx.service.cache.ServerCacheManager;
import io.mockx.service.store.ServerStoreManager;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ManagementService {

    private final org.springframework.context.MessageSource messageSource;


    private static final ObjectMapper MAPPER = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    private final ServerRepository serverRepository;
    private final ServerCacheManager serverCacheManager;
    private final ServerStoreManager serverStoreManager;
    private final RequestLogService requestLogService;
    private final ServerService serverService;
    private final ServerManager serverManager;

    /** Compat ctor: delegates with a null MessageSource (used by tests/manual wiring). */
    public ManagementService(ServerRepository serverRepository,
                             ServerCacheManager serverCacheManager,
                             ServerStoreManager serverStoreManager,
                             RequestLogService requestLogService,
                             ServerService serverService,
                             ServerManager serverManager) {
        this(serverRepository, serverCacheManager, serverStoreManager, requestLogService, serverService, serverManager, null);
    }

    public ManagementService(ServerRepository serverRepository,
                             ServerCacheManager serverCacheManager,
                             ServerStoreManager serverStoreManager,
                             RequestLogService requestLogService) {
        this(serverRepository, serverCacheManager, serverStoreManager, requestLogService, null, null, null);
    }

    @Autowired
    public ManagementService(ServerRepository serverRepository,
                             ServerCacheManager serverCacheManager,
                             ServerStoreManager serverStoreManager,
                             RequestLogService requestLogService,
                             ServerService serverService,
                             ServerManager serverManager,
                             org.springframework.context.MessageSource messageSource) {
        this.serverRepository = serverRepository;
        this.serverCacheManager = serverCacheManager;
        this.serverStoreManager = serverStoreManager;
        this.requestLogService = requestLogService;
        this.serverService = serverService;
        this.serverManager = serverManager;
        this.messageSource = messageSource;
    }

    public ManagementOverviewView overview(long serverId, int logLimit) {
        ServerEntity server = serverService == null
                ? serverRepository.findById(serverId).orElseThrow(() -> new ServiceException(MockxErrorCodeEnum.SERVER_NOT_FOUND))
                : serverService.getOrThrow(serverId);

        ServerSummaryView serverView = new ServerSummaryView(
                server.getId(), server.getName(), server.getProtocol().name(),
                server.getHost(), server.getPort(), server.getStatus().name(),
                server.getSourceTemplateId());

        List<RequestLogView> recent = requestLogService.recent(serverId, logLimit);
        List<Map<String, Object>> sessions = sessionsSnapshot(serverId);
        List<Map<String, Object>> panels = parsePanels(server.getPanelsJson());
        if (panels.isEmpty() && !sessions.isEmpty()) {
            panels = Collections.singletonList(defaultSessionsPanel());
        }

        return new ManagementOverviewView(
                serverView,
                serverCacheManager.snapshot(serverId),
                serverStoreManager.snapshotAll(serverId, 100),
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
        panel.put("title", messageSource == null ? "ui.panel.runtime.sessions"
                : messageSource.getMessage("ui.panel.runtime.sessions", null,
                        org.springframework.context.i18n.LocaleContextHolder.getLocale()));
        panel.put("type", "table");
        Map<String, Object> source = new LinkedHashMap<>();
        source.put("type", "sessions");
        panel.put("source", source);
        return panel;
    }

    private List<Map<String, Object>> parsePanels(String json) {
        if (StringUtils.isBlank(json)) return Collections.emptyList();
        try {
            return MAPPER.readValue(json, new TypeReference<List<Map<String, Object>>>() {
            });
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }
}
