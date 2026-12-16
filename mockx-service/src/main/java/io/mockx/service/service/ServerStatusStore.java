package io.mockx.service.service;

import io.mockx.service.entity.enums.ServerStatusEnum;
import io.mockx.service.repository.ServerRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;


@Service
public class ServerStatusStore {

    private final ServerRepository serverRepository;

    public ServerStatusStore(ServerRepository serverRepository) {
        this.serverRepository = serverRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void update(Long serverId, ServerStatusEnum status) {
        serverRepository.updateStatus(serverId, status);
    }
}
