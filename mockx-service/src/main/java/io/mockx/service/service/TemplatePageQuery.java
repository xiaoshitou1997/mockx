package io.mockx.service.service;

import io.mockx.service.entity.enums.ProtocolEnum;
import io.mockx.service.entity.enums.TemplateScopeEnum;

public record TemplatePageQuery(Integer pageNumber, Integer pageSize, String keyword, ProtocolEnum protocol, String category,
                                TemplateScopeEnum scope) {

    public TemplatePageQuery {
        pageNumber = pageNumber == null || pageNumber < 1 ? 1 : pageNumber;
        pageSize = pageSize == null || pageSize < 1 ? 20 : Math.min(pageSize, 100);
    }
}
