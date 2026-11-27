package io.mockx.security;

import io.mockx.common.error.CommonErrorCodeEnum;

import io.mockx.common.error.ServiceException;
import io.mockx.exception.MockxErrorCodeEnum;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecurityUtilsTest {

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void currentReturnsPrincipal() {
        authenticate(new UserPrincipal(3L, "carol", "USER"));
        UserPrincipal p = SecurityUtils.current();
        assertEquals(3L, p.getUserId());
        assertEquals("carol", p.getUsername());
    }

    @Test
    void noAuthenticationThrowsUnauthorized() {
        ServiceException e = assertThrows(ServiceException.class, SecurityUtils::current);
        assertEquals(CommonErrorCodeEnum.COMMON_UNAUTHORIZED, e.getErrorCode());
    }

    @Test
    void anonymousPrincipalThrowsUnauthorized() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("anonymous", null, Collections.emptyList()));
        assertThrows(ServiceException.class, SecurityUtils::current);
    }

    @Test
    void currentUserIdReturnsPrincipalId() {
        authenticate(new UserPrincipal(5L, "dave", "USER"));
        assertEquals(5L, SecurityUtils.currentUserId());
    }

    @Test
    void isAdminTrueForAdminRole() {
        authenticate(new UserPrincipal(1L, "root", "ADMIN"));
        assertTrue(SecurityUtils.isAdmin());
    }

    @Test
    void isAdminFalseForUserRole() {
        authenticate(new UserPrincipal(2L, "eve", "USER"));
        assertFalse(SecurityUtils.isAdmin());
    }

    @Test
    void userPrincipalIsAdmin() {
        assertTrue(new UserPrincipal(1L, "root", "ADMIN").isAdmin());
        assertFalse(new UserPrincipal(2L, "eve", "USER").isAdmin());
    }

    private static void authenticate(UserPrincipal principal) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, Collections.emptyList()));
    }
}