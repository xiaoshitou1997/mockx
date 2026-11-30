package io.mockx.enums;

import io.mockx.common.i18n.I18nEnum;

import java.util.Locale;

public enum DiagnosticAction implements I18nEnum {
    START,
    STOP,
    RESTART,
    ADD_ENDPOINT,
    ADD_SCENE,
    REVIEW_CONFIGURATION;

    @Override
    public String messageKey() {
        return "status.diagnostic_action." + name().toLowerCase(Locale.ROOT);
    }
}
