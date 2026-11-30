package io.mockx.enums;

import io.mockx.common.i18n.I18nEnum;
import org.apache.commons.lang3.StringUtils;

import java.util.Locale;

public enum ResponseMode implements I18nEnum {
    SCENE,
    SCRIPT;

    public static ResponseMode from(String value) {
        return StringUtils.isBlank(value) ? SCENE : ResponseMode.valueOf(value);
    }

    @Override
    public String messageKey() {
        return "status.response_mode." + name().toLowerCase(Locale.ROOT);
    }
}
