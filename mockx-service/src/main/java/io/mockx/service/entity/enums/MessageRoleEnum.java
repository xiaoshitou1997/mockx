package io.mockx.service.entity.enums;

import io.mockx.common.error.Localizable;
import io.mockx.common.i18n.LocaleKeys;

import java.util.Locale;


public enum MessageRoleEnum implements Localizable {
    USER,
    ASSISTANT,
    TOOL,
    SYSTEM;

    public String wireValue() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static MessageRoleEnum fromWire(String value) {
        return valueOf(value.toUpperCase(Locale.ROOT));
    }

    @Override
    public String getLocaleKey() {
        return LocaleKeys.baseKey("dict", this);
    }
}
