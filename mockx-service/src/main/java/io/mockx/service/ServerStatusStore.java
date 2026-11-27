package io.mockx.service;

import io.mockx.enums.ServerStatus;
import io.mockx.repository.ServerRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Server 运行状态的独立小事务写入口：STARTING/RUNNING/STOPPED/ERROR 状态迁移各自短事务提交，
 * 不与 Netty bind 等网络 IO 共享事务边界（ServerManager 编排层在事务外执行）。
 */
@Service
public class ServerStatusStore {

    private final ServerRepository serverRepository;

    public ServerStatusStore(ServerRepository serverRepository) {
        this.serverRepository = serverRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void update(Long serverId, ServerStatus status) {
        serverRepository.updateStatus(serverId, status);
    }
}
