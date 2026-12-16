package io.mockx.service.entity.enums;

import io.mockx.common.error.Localizable;
import io.mockx.common.i18n.LocaleKeys;
import org.apache.commons.lang3.StringUtils;



public enum ResponseModeEnum implements Localizable {
    SCENE,
    SCRIPT;

    public static ResponseModeEnum from(String value) {
        return StringUtils.isBlank(value) ? SCENE : ResponseModeEnum.valueOf(value);
    }

    @Override
    public String getLocaleKey() {
        return LocaleKeys.baseKey("dict", this);
    }
}
