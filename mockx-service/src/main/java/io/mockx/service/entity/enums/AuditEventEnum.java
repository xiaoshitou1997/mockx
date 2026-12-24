package io.mockx.service.entity.enums;

import io.mockx.common.error.Localizable;
import io.mockx.common.i18n.LocaleKeys;

import static io.mockx.service.entity.enums.AuditCategory.*;
import static io.mockx.service.entity.enums.AuditResource.*;

/**
 * 审计事件目录（方案 E，用户裁决：action+resourceType 合并为单一事件身份）。
 * 一个事件类型 = 一类可审写操作 = 恰好对应一个写端点（@Audited 端点注解 + 启动覆盖守卫）。
 * 每值挂两个元数据：
 * - category：动作分类（按动作性质）——BUSINESS=业务操作（用户对自有资产的自服务写操作，
 *   用户面「审计日志」可见，actor 界定=本人）；GOVERNANCE=治理操作（管理员对平台/用户/配置
 *   的管理动作，仅管理台审计出现）。
 * - resource：目标资源大类（与事件族前缀一一对应），经 /api/dicts/audit_resource 下发，
 *   审计筛选资源下拉的单一事实源。
 * ANNOUNCEMENT_* 为历史行专属（公告功能已退役，仅回填存量可读）。
 */
public enum AuditEventEnum implements Localizable {
    SERVER_CREATE(BUSINESS, SERVER), SERVER_UPDATE(BUSINESS, SERVER), SERVER_DELETE(BUSINESS, SERVER), SERVER_START(BUSINESS, SERVER), SERVER_STOP(BUSINESS, SERVER), SERVER_RESTART(BUSINESS, SERVER), SERVER_REQUEST_RECORD(BUSINESS, SERVER),
    ENDPOINT_CREATE(BUSINESS, ENDPOINT), ENDPOINT_UPDATE(BUSINESS, ENDPOINT), ENDPOINT_DELETE(BUSINESS, ENDPOINT),
    SCENE_CREATE(BUSINESS, SCENE), SCENE_UPDATE(BUSINESS, SCENE), SCENE_DELETE(BUSINESS, SCENE),
    API_KEY_CREATE(BUSINESS, API_KEY), API_KEY_RENAME(BUSINESS, API_KEY), API_KEY_REVOKE(BUSINESS, API_KEY), API_KEY_DELETE(BUSINESS, API_KEY),
    TEMPLATE_CREATE(BUSINESS, TEMPLATE), TEMPLATE_RENAME(BUSINESS, TEMPLATE), TEMPLATE_INSTANTIATE(BUSINESS, TEMPLATE), TEMPLATE_IMPORT(BUSINESS, TEMPLATE), TEMPLATE_DELETE(BUSINESS, TEMPLATE),
    ATTACHMENT_CREATE(BUSINESS, ATTACHMENT), ATTACHMENT_DELETE(BUSINESS, ATTACHMENT),
    CONVERSATION_CREATE(BUSINESS, CONVERSATION), CONVERSATION_UPDATE(BUSINESS, CONVERSATION), CONVERSATION_DELETE(BUSINESS, CONVERSATION), CONVERSATION_ARCHIVE(BUSINESS, CONVERSATION), CONVERSATION_RESTORE(BUSINESS, CONVERSATION), CONVERSATION_PLAN_EXECUTE(BUSINESS, CONVERSATION),
    WORKSPACE_CREATE(BUSINESS, WORKSPACE), WORKSPACE_UPDATE(BUSINESS, WORKSPACE), WORKSPACE_DELETE(BUSINESS, WORKSPACE), WORKSPACE_TRANSFER(GOVERNANCE, WORKSPACE),
    WORKSPACE_MEMBER_INVITE(BUSINESS, WORKSPACE), WORKSPACE_MEMBER_REMOVE(BUSINESS, WORKSPACE), WORKSPACE_MEMBER_ROLE(BUSINESS, WORKSPACE),
    USER_CREATE(GOVERNANCE, USER), USER_UPDATE(GOVERNANCE, USER), USER_DELETE(GOVERNANCE, USER), USER_ENABLE(GOVERNANCE, USER), USER_DISABLE(GOVERNANCE, USER), USER_PASSWORD_RESET(GOVERNANCE, USER),
    USER_PROFILE_UPDATE(BUSINESS, USER), USER_PASSWORD_CHANGE(BUSINESS, USER), USER_REGISTER(BUSINESS, USER),
    SETTING_UPDATE(GOVERNANCE, SETTING),
    ANNOUNCEMENT_UPSERT(GOVERNANCE, ANNOUNCEMENT), ANNOUNCEMENT_DELETE(GOVERNANCE, ANNOUNCEMENT);

    private final AuditCategory category;
    private final AuditResource resource;

    AuditEventEnum(AuditCategory category, AuditResource resource) {
        this.category = category;
        this.resource = resource;
    }

    /** 动作分类：BUSINESS=业务操作（用户面审计可见=actor 本人）；GOVERNANCE=治理操作（仅管理台审计出现）。 */
    public AuditCategory getCategory() {
        return category;
    }

    public AuditResource getResource() {
        return resource;
    }

    @Override
    public String getLocaleKey() {
        return LocaleKeys.baseKey("dict", this);
    }

    /** 用户面可见事件名集（category=BUSINESS）：用户面审计查询的可见性边界——治理事件不下发。 */
    public static java.util.Set<String> businessEventNames() {
        return java.util.Arrays.stream(values())
                .filter(e -> e.category == AuditCategory.BUSINESS)
                .map(Enum::name)
                .collect(java.util.stream.Collectors.toCollection(java.util.LinkedHashSet::new));
    }
}
