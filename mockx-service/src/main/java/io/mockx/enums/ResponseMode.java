package io.mockx.enums;

import org.apache.commons.lang3.StringUtils;

public enum ResponseMode {
    SCENE,
    SCRIPT;

    public static ResponseMode from(String value) {
        return StringUtils.isBlank(value) ? SCENE : ResponseMode.valueOf(value);
    }
}
