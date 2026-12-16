package io.mockx.service.entity.enums;

import io.mockx.common.error.Localizable;
import io.mockx.common.i18n.LocaleKeys;



public enum AvpTypeEnum implements Localizable {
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
    public String getLocaleKey() {
        return LocaleKeys.baseKey("dict", this);
    }
}