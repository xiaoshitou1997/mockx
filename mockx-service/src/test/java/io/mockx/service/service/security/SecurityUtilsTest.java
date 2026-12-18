package io.mockx.service.service.security;

import io.mockx.common.error.CommonErrorCodeEnum;

import io.mockx.common.error.ServiceException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import io.mockx.service.service.security.SecurityUtils;
import io.mockx.service.service.security.UserPrincipal;

class SecurityUtilsTest {

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void currentReturnsPrincipal() {
        authenticate(new UserPrincipal(3L, "carol", "USER"));
        UserPrincipal p = SecurityUtils.current();
        assertThat(p.getUserId()).isEqualTo(3L);
        assertThat(p.getUsername()).isEqualTo("carol");
    }

    @Test
    void noAuthenticationThrowsUnauthorized() {
        ServiceException e = catchThrowableOfType(SecurityUtils::current, ServiceException.class);
        assertThat(e).isNotNull();
        assertThat(e.getErrorCode()).isEqualTo(CommonErrorCodeEnum.COMMON_UNAUTHORIZED);
    }

    @Test
    void anonymousPrincipalThrowsUnauthorized() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("anonymous", null, Collections.emptyList()));
        assertThatThrownBy(SecurityUtils::current).isInstanceOf(ServiceException.class);
    }

    @Test
    void currentUserIdReturnsPrincipalId() {
        authenticate(new UserPrincipal(5L, "dave", "USER"));
        assertThat(SecurityUtils.currentUserId()).isEqualTo(5L);
    }

    @Test
    void isAdminTrueForPlatformAdminRoles() {
        authenticate(new UserPrincipal(1L, "root", "SUPER"));
        assertThat(SecurityUtils.isAdmin()).isTrue();
        authenticate(new UserPrincipal(4L, "ops", "OPS"));
        assertThat(SecurityUtils.isAdmin()).isTrue();
        authenticate(new UserPrincipal(6L, "auditor", "AUDITOR"));
        assertThat(SecurityUtils.isAdmin()).isTrue();
    }

    @Test
    void isAdminFalseForUserRole() {
        authenticate(new UserPrincipal(2L, "eve", "USER"));
        assertThat(SecurityUtils.isAdmin()).isFalse();
    }

    @Test
    void userPrincipalIsAdmin() {
        assertThat(new UserPrincipal(1L, "root", "SUPER").isAdmin()).isTrue();
        assertThat(new UserPrincipal(2L, "eve", "USER").isAdmin()).isFalse();
    }

    private static void authenticate(UserPrincipal principal) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, Collections.emptyList()));
    }
}
