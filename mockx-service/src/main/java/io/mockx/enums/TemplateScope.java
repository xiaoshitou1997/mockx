package io.mockx.enums;

import io.mockx.common.i18n.I18nEnum;

import java.util.Locale;

public enum TemplateScope implements I18nEnum {
    SYSTEM,
    WORKSPACE,
    USER;

    @Override
    public String messageKey() {
        return "status.template_scope." + name().toLowerCase(Locale.ROOT);
    }
}
