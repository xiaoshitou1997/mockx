package io.mockx.enums;

import io.mockx.common.i18n.I18nEnum;

import java.util.Locale;

public enum ServerEnvironment implements I18nEnum {
    DEVELOPMENT,
    TEST,
    STAGING,
    PRODUCTION;

    @Override
    public String messageKey() {
        return "status.server_environment." + name().toLowerCase(Locale.ROOT);
    }
}
