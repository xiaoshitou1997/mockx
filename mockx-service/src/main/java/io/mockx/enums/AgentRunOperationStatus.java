package io.mockx.enums;

import io.mockx.common.i18n.I18nEnum;

import java.util.Locale;

public enum AgentRunOperationStatus implements I18nEnum {
    RUNNING,
    COMPLETED,
    FAILED,
    BLOCKED;

    @Override
    public String messageKey() {
        return "status.agent_run_operation_status." + name().toLowerCase(Locale.ROOT);
    }
}
