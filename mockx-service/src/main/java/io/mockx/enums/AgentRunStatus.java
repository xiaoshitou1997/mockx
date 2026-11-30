package io.mockx.enums;

import io.mockx.common.i18n.I18nEnum;

import java.util.Locale;

public enum AgentRunStatus implements I18nEnum {
    RUNNING,
    COMPLETED,
    CANCELLED,
    FAILED;

    @Override
    public String messageKey() {
        return "status.agent_run_status." + name().toLowerCase(Locale.ROOT);
    }
}
