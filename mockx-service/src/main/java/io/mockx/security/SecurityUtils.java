package io.mockx.security;

import io.mockx.common.error.CommonErrorCodeEnum;

import io.mockx.common.error.ServiceException;
import io.mockx.exception.MockxErrorCodeEnum;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * 获取当前登录用户的便捷方法。
 */
public final class SecurityUtils {

    private SecurityUtils() {
    }

    public static UserPrincipal current() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof UserPrincipal)) {
            throw new ServiceException(CommonErrorCodeEnum.COMMON_UNAUTHORIZED);
        }
        return (UserPrincipal) auth.getPrincipal();
    }

    public static Long currentUserId() {
        return current().getUserId();
    }

    public static boolean isAdmin() {
        return current().isAdmin();
    }
}
