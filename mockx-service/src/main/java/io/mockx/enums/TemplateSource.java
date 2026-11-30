package io.mockx.enums;

import io.mockx.common.i18n.I18nEnum;

import java.util.Locale;

public enum TemplateSource implements I18nEnum {
    BUILTIN,
    SERVER,
    IMPORTED;

    @Override
    public String messageKey() {
        return "status.template_source." + name().toLowerCase(Locale.ROOT);
    }
}
