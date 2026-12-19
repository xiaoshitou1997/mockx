package io.mockx.service.entity.enums;

import io.mockx.common.error.Localizable;
import io.mockx.common.i18n.LocaleKeys;



public enum AuditActionEnum implements Localizable {
    CREATE,
    UPDATE,
    START,
    STOP,
    RESTART,
    DELETE,
    /** M2 管理台：管理域动作（V27 起列宽 varchar(32)，区分于业务域动作）。 */
    ADMIN_TRANSFER_WORKSPACE,
    ADMIN_UPSERT_ANNOUNCEMENT,
    ADMIN_DELETE_ANNOUNCEMENT,
    ADMIN_DELETE_WORKSPACE;

    @Override
    public String getLocaleKey() {
        return LocaleKeys.baseKey("dict", this);
    }
}
