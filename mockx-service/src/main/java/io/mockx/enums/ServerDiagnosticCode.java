package io.mockx.enums;

import io.mockx.common.i18n.I18nEnum;

import java.util.Locale;

public enum ServerDiagnosticCode implements I18nEnum {
    CONFIGURED_RUNNING_RUNTIME_STOPPED,
    CONFIGURED_STOPPED_RUNTIME_RUNNING,
    CONFIGURED_ERROR,
    NO_ENDPOINTS,
    NO_SCENES,
    RESTART_REQUIRED;

    @Override
    public String messageKey() {
        return "status.server_diagnostic_code." + name().toLowerCase(Locale.ROOT);
    }
}
