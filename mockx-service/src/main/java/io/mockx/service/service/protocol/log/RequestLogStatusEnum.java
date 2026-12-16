package io.mockx.service.service.protocol.log;

import io.mockx.common.error.Localizable;
import io.mockx.common.i18n.LocaleKeys;



public enum RequestLogStatusEnum implements Localizable {
    MATCHED,
    ENDPOINT_MISS,
    SCENE_MISS,
    ERROR;

    @Override
    public String getLocaleKey() {
        return LocaleKeys.baseKey("dict", this);
    }
}
