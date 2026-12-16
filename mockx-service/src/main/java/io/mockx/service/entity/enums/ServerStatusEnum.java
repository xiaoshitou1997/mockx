package io.mockx.service.entity.enums;

import io.mockx.common.error.Localizable;
import io.mockx.common.i18n.LocaleKeys;



public enum ServerStatusEnum implements Localizable {
    STOPPED,
    STARTING,
    RUNNING,
    ERROR;

    @Override
    public String getLocaleKey() {
        return LocaleKeys.baseKey("dict", this);
    }
}
