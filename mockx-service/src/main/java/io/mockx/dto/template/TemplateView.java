package io.mockx.dto.template;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;

/**
 * 模板详情载体：只承载展示层字段，不携带持久层 Entity（编码规范条款 6 / 硬约束）。
 * 由 {@code TemplateService#detail} 装配，Controller 直接序列化或二次裁剪。
 */
@Getter
@AllArgsConstructor
public class TemplateView {

    private final TemplateSummaryView summary;
    private final List<TemplateDetailEndpointView> endpoints;
}
