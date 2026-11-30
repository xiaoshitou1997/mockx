package io.mockx.service;

import io.mockx.protocol.log.RequestLogStatus;

public record RequestLogPageQuery(long serverId, long page, long size, RequestLogStatus status, Long endpointId) {
}
