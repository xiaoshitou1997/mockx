package io.mockx.service.entity.enums;

import io.mockx.common.error.Localizable;
import io.mockx.common.i18n.LocaleKeys;



public enum AuditResourceTypeEnum implements Localizable {
    SERVER,
    ENDPOINT,
    SCENE,
    /** M2 管理台：管理域资源（V27 起审计 CHECK 扩域）。 */
    WORKSPACE,
    ANNOUNCEMENT,
    /** 平台设计 D2：账户/设置域资源（V30 审计扩域）。 */
    USER,
    SETTING,
    /** 2026-12-22 审计改造：写操作拦截器全量兜底，资源枚举补齐（resource_type 列无 CHECK，免迁移）。 */
    API_KEY,
    TEMPLATE,
    ATTACHMENT,
    CONVERSATION;

    @Override
    public String getLocaleKey() {
        return LocaleKeys.baseKey("dict", this);
    }
}
