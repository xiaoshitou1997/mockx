package io.mockx.enums;

import io.mockx.common.i18n.I18nEnum;

import java.util.Locale;

public enum AuditAction implements I18nEnum {
    CREATE,
    UPDATE,
    START,
    STOP,
    RESTART,
    DELETE;

    @Override
    public String messageKey() {
        return "status.audit_action." + name().toLowerCase(Locale.ROOT);
    }
}
