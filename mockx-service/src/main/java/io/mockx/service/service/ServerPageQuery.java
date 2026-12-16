package io.mockx.service.service;

import io.mockx.service.entity.enums.ProtocolEnum;
import io.mockx.service.entity.enums.ServerEnvironmentEnum;
import io.mockx.service.entity.enums.ServerStatusEnum;

public record ServerPageQuery(Long workspaceId, Integer pageNumber, Integer pageSize, ProtocolEnum protocol, ServerStatusEnum status,
                              ServerEnvironmentEnum environment, String tag, String keyword) {

    public ServerPageQuery {
        pageNumber = pageNumber == null || pageNumber < 1 ? 1 : pageNumber;
        pageSize = pageSize == null || pageSize < 1 ? 20 : Math.min(pageSize, 100);
    }
}
