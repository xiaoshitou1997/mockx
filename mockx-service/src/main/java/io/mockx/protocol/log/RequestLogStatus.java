package io.mockx.protocol.log;

import io.mockx.common.i18n.I18nEnum;

import java.util.Locale;

public enum RequestLogStatus implements I18nEnum {
    MATCHED,
    ENDPOINT_MISS,
    SCENE_MISS,
    ERROR;

    @Override
    public String messageKey() {
        return "status.request_log_status." + name().toLowerCase(Locale.ROOT);
    }
}
