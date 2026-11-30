package io.mockx.enums;

import io.mockx.common.i18n.I18nEnum;

import java.util.Locale;

public enum ServerLimitation implements I18nEnum {
    COAP_ENDPOINT_CHANGES_REQUIRE_RESTART;

    @Override
    public String messageKey() {
        return "status.server_limitation." + name().toLowerCase(Locale.ROOT);
    }
}
