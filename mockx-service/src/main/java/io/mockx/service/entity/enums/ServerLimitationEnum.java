package io.mockx.service.entity.enums;

import io.mockx.common.error.Localizable;
import io.mockx.common.i18n.LocaleKeys;



public enum ServerLimitationEnum implements Localizable {
    COAP_ENDPOINT_CHANGES_REQUIRE_RESTART;

    @Override
    public String getLocaleKey() {
        return LocaleKeys.baseKey("dict", this);
    }
}
