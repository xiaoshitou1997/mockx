package io.mockx.enums;

import io.mockx.common.i18n.I18nEnum;

import java.util.Locale;

public enum MessageRole implements I18nEnum {
    USER,
    ASSISTANT,
    TOOL,
    SYSTEM;

    public String wireValue() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static MessageRole fromWire(String value) {
        return valueOf(value.toUpperCase(Locale.ROOT));
    }

    @Override
    public String messageKey() {
        return "status.message_role." + wireValue();
    }
}
