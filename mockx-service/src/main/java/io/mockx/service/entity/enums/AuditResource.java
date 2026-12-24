package io.mockx.service.entity.enums;

import io.mockx.common.error.Localizable;
import io.mockx.common.i18n.LocaleKeys;

/**
 * 审计资源域：事件作用的目标资源大类，与事件族前缀一一对应。
 * 经 /api/dicts/audit_resource 下发双语词条，审计筛选的资源下拉以此为单一事实源。
 */
public enum AuditResource implements Localizable {
    SERVER, ENDPOINT, SCENE, API_KEY, TEMPLATE, ATTACHMENT, CONVERSATION, WORKSPACE, USER, SETTING, ANNOUNCEMENT;

    @Override
    public String getLocaleKey() {
        return LocaleKeys.baseKey("dict", this);
    }
}
