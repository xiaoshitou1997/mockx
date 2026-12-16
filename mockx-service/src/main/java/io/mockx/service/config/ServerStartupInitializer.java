package io.mockx.service.config;

import org.springframework.data.domain.PageRequest;
import io.mockx.service.entity.ServerEntity;
import io.mockx.service.entity.enums.ServerStatusEnum;
import io.mockx.service.repository.ServerRepository;
import io.mockx.service.service.ServerManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.List;


@Component
public class ServerStartupInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ServerStartupInitializer.class);

    private final ServerRepository serverRepository;
    private final ServerManager serverManager;

    public ServerStartupInitializer(ServerRepository serverRepository, ServerManager serverManager) {
        this.serverRepository = serverRepository;
        this.serverManager = serverManager;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<ServerEntity> servers = serverRepository.findByUserAndStatus(null, ServerStatusEnum.RUNNING,
                PageRequest.of(0, ServerRepository.MAX_SERVER_ROWS)).getContent();
        int success = 0;
        int failed = 0;
        for (ServerEntity server : servers) {
            try {
                serverManager.start(server);
                success++;
            } catch (Exception e) {
                failed++;
                log.warn("Failed to restore running server: id={}", server.getId(), e);
            }
        }
        if (!servers.isEmpty()) {
            log.info("Running-server restore finished: total={} success={} failed={}", servers.size(), success, failed);
        }
    }
}
