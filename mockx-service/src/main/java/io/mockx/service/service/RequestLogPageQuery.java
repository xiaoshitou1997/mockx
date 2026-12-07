package io.mockx.service.service;

import io.mockx.common.web.PageQuery;
import io.mockx.service.protocol.log.RequestLogStatusEnum;

public record RequestLogPageQuery(long serverId, Integer page, Integer size, RequestLogStatusEnum status, Long endpointId)
        implements PageQuery {

    public RequestLogPageQuery {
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
        return null;
    }
}
