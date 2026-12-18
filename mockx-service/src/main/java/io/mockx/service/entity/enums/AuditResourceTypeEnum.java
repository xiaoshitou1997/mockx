package io.mockx.service.entity.enums;

import io.mockx.common.error.Localizable;
import io.mockx.common.i18n.LocaleKeys;



public enum AuditResourceTypeEnum implements Localizable {
    SERVER,
    ENDPOINT,
    SCENE,
    /** M2 管理台：管理域资源（V27 起审计 CHECK 扩域）。 */
    WORKSPACE,
    ANNOUNCEMENT;

    @Override
    public String getLocaleKey() {
        return LocaleKeys.baseKey("dict", this);
    }
}
