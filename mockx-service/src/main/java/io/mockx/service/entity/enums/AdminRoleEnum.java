package io.mockx.service.entity.enums;

/**
 * 平台管理端固定角色（2026-12-17 两表分离裁决）。
 * 不参与业务 RBAC：SUPER 全权、OPS 运维、AUDITOR 只读审计。
 */
public enum AdminRoleEnum {

    SUPER,

    OPS,

    AUDITOR;
}
