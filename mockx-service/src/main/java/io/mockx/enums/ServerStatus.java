package io.mockx.enums;

import io.mockx.common.i18n.I18nEnum;

import java.util.Locale;

public enum ServerStatus implements I18nEnum {
    STOPPED,
    STARTING,
    RUNNING,
    ERROR;

    @Override
    public String messageKey() {
        return "status.server_status." + name().toLowerCase(Locale.ROOT);
    }
}
