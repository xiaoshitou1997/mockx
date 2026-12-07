package io.mockx.service.service;

import io.mockx.common.web.PageQuery;
import io.mockx.service.enums.ProtocolEnum;
import io.mockx.service.enums.ServerEnvironmentEnum;
import io.mockx.service.enums.ServerStatusEnum;

public record ServerPageQuery(Long workspaceId, Integer page, Integer size, ProtocolEnum protocol, ServerStatusEnum status,
                              ServerEnvironmentEnum environment, String tag, String keyword, String sort, String direction)
        implements PageQuery {

    public ServerPageQuery {
        page = page == null ? PageQuery.DEFAULT_PAGE : page;
        size = size == null ? PageQuery.DEFAULT_SIZE : size;
    }

    @Override
    public Integer getPage() {
        return page;
    }

    @Override
    public Integer getSize() {
        return size;
    }

    @Override
    public String getSort() {
        return sort;
    }
}
