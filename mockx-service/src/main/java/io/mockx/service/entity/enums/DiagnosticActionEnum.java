package io.mockx.service.entity.enums;

import io.mockx.common.error.Localizable;
import io.mockx.common.i18n.LocaleKeys;



public enum DiagnosticActionEnum implements Localizable {
    START,
    STOP,
    RESTART,
    ADD_ENDPOINT,
    ADD_SCENE,
    REVIEW_CONFIGURATION;

    @Override
    public String getLocaleKey() {
        return LocaleKeys.baseKey("dict", this);
    }
}
