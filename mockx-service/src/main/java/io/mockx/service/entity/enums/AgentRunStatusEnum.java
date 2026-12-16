package io.mockx.service.entity.enums;

import io.mockx.common.error.Localizable;
import io.mockx.common.i18n.LocaleKeys;



public enum AgentRunStatusEnum implements Localizable {
    RUNNING,
    COMPLETED,
    CANCELLED,
    FAILED;

    @Override
    public String getLocaleKey() {
        return LocaleKeys.baseKey("dict", this);
    }
}
