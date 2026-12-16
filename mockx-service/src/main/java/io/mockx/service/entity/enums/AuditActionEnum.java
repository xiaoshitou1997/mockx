package io.mockx.service.entity.enums;

import io.mockx.common.error.Localizable;
import io.mockx.common.i18n.LocaleKeys;



public enum AuditActionEnum implements Localizable {
    CREATE,
    UPDATE,
    START,
    STOP,
    RESTART,
    DELETE;

    @Override
    public String getLocaleKey() {
        return LocaleKeys.baseKey("dict", this);
    }
}
