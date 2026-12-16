package io.mockx.service.service;

import io.mockx.service.service.protocol.log.RequestLogStatusEnum;

public record RequestLogPageQuery(long serverId, Integer pageNumber, Integer pageSize, RequestLogStatusEnum status, Long endpointId) {

    public RequestLogPageQuery {
        pageNumber = pageNumber == null || pageNumber < 1 ? 1 : pageNumber;
        pageSize = pageSize == null || pageSize < 1 ? 20 : Math.min(pageSize, 100);
    }
}
