package io.mockx.service.service;

import io.mockx.common.web.PageQuery;
import io.mockx.service.enums.ProtocolEnum;
import io.mockx.service.enums.TemplateScopeEnum;

public record TemplatePageQuery(Integer page, Integer size, String keyword, ProtocolEnum protocol, String category,
                                TemplateScopeEnum scope) implements PageQuery {

    public TemplatePageQuery {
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
