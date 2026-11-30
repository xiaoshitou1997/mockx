package io.mockx.service;

import io.mockx.enums.Protocol;
import io.mockx.enums.ServerEnvironment;
import io.mockx.enums.ServerStatus;

public record ServerPageQuery(Long workspaceId, long page, long size, Protocol protocol, ServerStatus status,
                              ServerEnvironment environment, String tag, String keyword, String sort, String direction) {
}
