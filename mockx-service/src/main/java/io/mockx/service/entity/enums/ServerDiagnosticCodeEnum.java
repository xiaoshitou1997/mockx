package io.mockx.service.entity.enums;

import io.mockx.common.error.Localizable;
import io.mockx.common.i18n.LocaleKeys;



public enum ServerDiagnosticCodeEnum implements Localizable {
    CONFIGURED_RUNNING_RUNTIME_STOPPED,
    CONFIGURED_STOPPED_RUNTIME_RUNNING,
    CONFIGURED_ERROR,
    NO_ENDPOINTS,
    NO_SCENES,
    RESTART_REQUIRED;

    @Override
    public String getLocaleKey() {
        return LocaleKeys.baseKey("dict", this);
    }
}
