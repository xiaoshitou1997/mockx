package io.mockx.service.entity.enums;

import io.mockx.common.error.Localizable;
import io.mockx.common.i18n.LocaleKeys;

/**
 * 审计事件目录（2026-12-23 方案 E，用户裁决：action+resourceType 合并为单一事件身份）。
 * 一个事件类型 = 一类可审写操作 = 恰好对应一个端点（AuditWriteFilter 显式映射表的值域）；
 * 命名 <资源>_<动作>，资源族 = 前缀（目录按资源分组阅读）。ANNOUNCEMENT_* 为历史行专属
 * （公告功能已退役，仅回填存量可读）。
 */
public enum AuditEventEnum implements Localizable {
    // 服务器
    SERVER_CREATE, SERVER_UPDATE, SERVER_DELETE, SERVER_START, SERVER_STOP, SERVER_RESTART, SERVER_REQUEST_RECORD,
    // 端点 / 场景
    ENDPOINT_CREATE, ENDPOINT_UPDATE, ENDPOINT_DELETE,
    SCENE_CREATE, SCENE_UPDATE, SCENE_DELETE,
    // 凭证 / 模板 / 附件
    API_KEY_CREATE, API_KEY_REVOKE,
    TEMPLATE_CREATE, TEMPLATE_INSTANTIATE, TEMPLATE_IMPORT, TEMPLATE_DELETE,
    ATTACHMENT_CREATE, ATTACHMENT_DELETE,
    // 会话
    CONVERSATION_CREATE, CONVERSATION_UPDATE, CONVERSATION_DELETE, CONVERSATION_ARCHIVE, CONVERSATION_RESTORE, CONVERSATION_PLAN_EXECUTE,
    // 工作区
    WORKSPACE_CREATE, WORKSPACE_UPDATE, WORKSPACE_DELETE, WORKSPACE_TRANSFER,
    WORKSPACE_MEMBER_INVITE, WORKSPACE_MEMBER_REMOVE, WORKSPACE_MEMBER_ROLE,
    // 用户与设置
    USER_CREATE, USER_UPDATE, USER_DELETE, USER_ENABLE, USER_DISABLE, USER_PASSWORD_RESET, USER_PROFILE_UPDATE, USER_PASSWORD_CHANGE, USER_REGISTER,
    SETTING_UPDATE,
    // 公告（历史行专属）
    ANNOUNCEMENT_UPSERT, ANNOUNCEMENT_DELETE;

    @Override
    public String getLocaleKey() {
        return LocaleKeys.baseKey("dict", this);
    }
}
