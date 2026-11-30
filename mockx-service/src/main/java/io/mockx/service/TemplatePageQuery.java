package io.mockx.service;

import io.mockx.enums.Protocol;
import io.mockx.enums.TemplateScope;

public record TemplatePageQuery(long page, long size, String keyword, Protocol protocol, String category,
                                TemplateScope scope) {
}
