package io.mockx.enums;

import io.mockx.common.i18n.I18nEnum;

import java.util.Locale;

public enum AvpType implements I18nEnum {
    UNSIGNED32,
    UNSIGNED64,
    INTEGER32,
    ENUMERATED,
    TIME,
    UTF8STRING,
    IDENTITY,
    ADDRESS,
    OCTETSTRING,
    GROUPED;

    @Override
    public String messageKey() {
        return "status.avp_type." + name().toLowerCase(Locale.ROOT);
    }
}