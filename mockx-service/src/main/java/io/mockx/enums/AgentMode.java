package io.mockx.enums;

import io.mockx.common.i18n.I18nEnum;

import java.util.Locale;

public enum AgentMode implements I18nEnum {
    PLAN,
    BUILD;

    @Override
    public String messageKey() {
        return "status.agent_mode." + name().toLowerCase(Locale.ROOT);
    }
}
