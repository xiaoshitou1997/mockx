package io.mockx.service.entity.enums;

/**
 * 审计事件分类（按动作性质，非发生界面）：
 * BUSINESS=业务操作——用户对自有资产的自服务写操作（用户面「审计日志」可见，actor 界定=本人）；
 * GOVERNANCE=治理操作——管理员对平台/用户/配置的管理动作（仅管理台审计出现）。
 */
public enum AuditCategory {
    BUSINESS, GOVERNANCE
}
