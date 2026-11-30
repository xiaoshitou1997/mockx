package io.mockx.enums;

import io.mockx.common.i18n.I18nEnum;

import java.util.Locale;

public enum DiagnosticSeverity implements I18nEnum {
    INFO,
    WARNING,
    ERROR;

    @Override
    public String messageKey() {
        return "status.diagnostic_severity." + name().toLowerCase(Locale.ROOT);
    }
}
