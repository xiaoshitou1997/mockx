package io.mockx.service.service.security;

import io.mockx.common.error.Asserts;
import io.mockx.common.error.CommonErrorCodeEnum;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import io.mockx.service.service.security.UserPrincipal;

public final class SecurityUtils {

    private SecurityUtils() {
    }

    public static UserPrincipal current() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Asserts.isTrue(auth != null && auth.getPrincipal() instanceof UserPrincipal,
                CommonErrorCodeEnum.COMMON_UNAUTHORIZED);
        return (UserPrincipal) auth.getPrincipal();
    }

    public static Long currentUserId() {
        return current().getUserId();
    }

    public static boolean isAdmin() {
        return current().isAdmin();
    }
}
