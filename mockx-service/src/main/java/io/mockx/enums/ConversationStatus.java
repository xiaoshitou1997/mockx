package io.mockx.enums;

import io.mockx.common.i18n.I18nEnum;

import java.util.Locale;

public enum ConversationStatus implements I18nEnum {
    ACTIVE,
    ARCHIVED;

    @Override
    public String messageKey() {
        return "status.conversation_status." + name().toLowerCase(Locale.ROOT);
    }
}
