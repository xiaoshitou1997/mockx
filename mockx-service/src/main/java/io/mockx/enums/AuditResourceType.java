package io.mockx.enums;

import io.mockx.common.i18n.I18nEnum;

import java.util.Locale;

public enum AuditResourceType implements I18nEnum {
    SERVER,
    ENDPOINT,
    SCENE;

    @Override
    public String messageKey() {
        return "status.audit_resource_type." + name().toLowerCase(Locale.ROOT);
    }
}
