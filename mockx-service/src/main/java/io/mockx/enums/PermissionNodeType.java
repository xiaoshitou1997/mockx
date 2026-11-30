package io.mockx.enums;

import io.mockx.common.i18n.I18nEnum;

import java.util.Locale;

public enum PermissionNodeType implements I18nEnum {

    DIRECTORY,

    PAGE,

    ACTION;

    @Override
    public String messageKey() {
        return "status.permission_node_type." + name().toLowerCase(Locale.ROOT);
    }
}
