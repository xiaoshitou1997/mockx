package io.mockx.service.service.security;

import io.mockx.service.entity.enums.AdminRoleEnum;
import lombok.Getter;

/**
 * 认证主体（R1' 合表改向）：单一 users 表账号，role ∈ USER/SUPER/OPS/AUDITOR。
 * isAdmin = role ∈ SUPER/OPS/AUDITOR（平台管理员=特权用户）；
 * 权限点体系已退役——业务约束在 Service 层（工作区归属 + 配额）。
 */
@Getter
public class UserPrincipal {

    private final Long userId;
    private final String username;
    private final String role;

    public UserPrincipal(Long userId, String username, String role) {
        this.userId = userId;
        this.username = username;
        this.role = role;
    }

    /** 平台管理员判定：role ∈ SUPER/OPS/AUDITOR（AdminRoleEnum 值域）。 */
    public boolean isAdmin() {
        if (role == null) {
            return false;
        }
        try {
            AdminRoleEnum.valueOf(role);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
