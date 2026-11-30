package io.mockx.enums;

import io.mockx.common.i18n.I18nEnum;

import java.util.Locale;

public enum RuntimeServerStatus implements I18nEnum {
    RUNNING,
    STOPPED;

    @Override
    public String messageKey() {
        return "status.runtime_server_status." + name().toLowerCase(Locale.ROOT);
    }
}
