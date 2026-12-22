package io.mockx.service.controller;

import io.mockx.common.error.Asserts;
import io.mockx.common.error.CommonErrorCodeEnum;
import io.mockx.service.entity.enums.AdminRoleEnum;
import io.mockx.service.service.security.SecurityUtils;
import io.mockx.service.service.security.UserPrincipal;
import org.springframework.stereotype.Component;

/**
 * 管理端角色断言（原 AdminM2Controller/AdminWorkspaceController 私有方法收拢，2026-12-22
 * 命名与职责归位改造）：链内 hasAnyAuthority 之外的双保险，AUDITOR 只读。框架链是主门，
 * 这里的断言是兜底——两道都要过。
 */
@Component
public class AdminRoleGuards {

    /** 管理端读面：SUPER/OPS/AUDITOR 皆可（链内已认证，角色断言双保险）。 */
    public void requireAnyAdminRole() {
        UserPrincipal principal = SecurityUtils.current();
        Asserts.notNull(principal, CommonErrorCodeEnum.COMMON_UNAUTHORIZED);
        try {
            AdminRoleEnum.valueOf(principal.getRole());
        } catch (IllegalArgumentException e) {
            throw Asserts.fail(CommonErrorCodeEnum.COMMON_FORBIDDEN);
        }
    }

    /** 管理端写面：仅 SUPER/OPS；AUDITOR 只读。 */
    public void requireWriteRole() {
        UserPrincipal principal = SecurityUtils.current();
        Asserts.notNull(principal, CommonErrorCodeEnum.COMMON_UNAUTHORIZED);
        AdminRoleEnum role;
        try {
            role = AdminRoleEnum.valueOf(principal.getRole());
        } catch (IllegalArgumentException e) {
            throw Asserts.fail(CommonErrorCodeEnum.COMMON_FORBIDDEN);
        }
        Asserts.isTrue(role == AdminRoleEnum.SUPER || role == AdminRoleEnum.OPS,
                CommonErrorCodeEnum.COMMON_FORBIDDEN);
    }
}
