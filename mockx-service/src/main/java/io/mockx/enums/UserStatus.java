package io.mockx.enums;

import io.mockx.common.i18n.I18nEnum;

import java.util.Locale;

public enum UserStatus implements I18nEnum {
    ENABLED,
    DISABLED;

    @Override
    public String messageKey() {
        return "status.user_status." + name().toLowerCase(Locale.ROOT);
    }
}
