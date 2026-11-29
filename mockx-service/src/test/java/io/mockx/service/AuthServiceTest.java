package io.mockx.service;

import io.mockx.common.error.ServiceException;
import io.mockx.dto.auth.LoginRequest;
import io.mockx.entity.UserEntity;
import io.mockx.enums.UserStatus;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.security.JwtService;
import io.mockx.security.PermissionResolver;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * AuthService unit tests: login failure anti-enumeration, disabled account rejection, and throttling after repeated failures.
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock UserService userService;
    @Mock PasswordEncoder passwordEncoder;
    @Mock JwtService jwtService;
    @Mock PermissionResolver permissionResolver;

    private AuthService service() {
        return new AuthService(userService, passwordEncoder, jwtService, permissionResolver);
    }

    private UserEntity user(String username, String passwordHash, UserStatus status) {
        UserEntity u = new UserEntity();
        u.setId(1L);
        u.setUsername(username);
        u.setPassword(passwordHash);
        u.setRole("USER");
        u.setStatus(status);
        return u;
    }

    @Test
    void loginRejectsUnknownAccountWithGenericFailure() {
        when(userService.getByUsername("ghost")).thenReturn(null);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service().login(new LoginRequest("ghost", "whatever")));

        // Unknown account and wrong password share the same error code to prevent account enumeration
        assertEquals("COMMON_LOGIN_FAILED", ex.getErrorCode().code());
    }

    @Test
    void loginRejectsWrongPasswordWithGenericFailure() {
        when(userService.getByUsername("bob")).thenReturn(user("bob", "$2a$hash", UserStatus.ENABLED));
        when(passwordEncoder.matches("wrong", "$2a$hash")).thenReturn(false);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service().login(new LoginRequest("bob", "wrong")));

        assertEquals("COMMON_LOGIN_FAILED", ex.getErrorCode().code());
    }

    @Test
    void loginRejectsDisabledAccount() {
        when(userService.getByUsername("bob")).thenReturn(user("bob", "$2a$hash", UserStatus.DISABLED));
        when(passwordEncoder.matches("right", "$2a$hash")).thenReturn(true);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service().login(new LoginRequest("bob", "right")));

        assertEquals(MockxErrorCodeEnum.USER_DISABLED, ex.getErrorCode());
    }

    @Test
    void loginSucceedsAndIssuesToken() {
        UserEntity enabled = user("bob", "$2a$hash", UserStatus.ENABLED);
        when(userService.getByUsername("bob")).thenReturn(enabled);
        when(passwordEncoder.matches("right", "$2a$hash")).thenReturn(true);
        when(jwtService.generate(1L, "bob", "USER")).thenReturn("jwt-token");
        when(permissionResolver.resolveGlobal("USER")).thenReturn(Collections.emptySet());

        var response = service().login(new LoginRequest("bob", "right"));

        assertEquals("jwt-token", response.getToken());
        assertEquals("bob", response.getUsername());
    }

    @Test
    void loginThrottlesAfterRepeatedFailures() {
        when(userService.getByUsername("bob")).thenReturn(user("bob", "$2a$hash", UserStatus.ENABLED));
        when(passwordEncoder.matches("wrong", "$2a$hash")).thenReturn(false);
        AuthService service = service();

        for (int i = 0; i < 10; i++) {
            assertThrows(ServiceException.class, () -> service.login(new LoginRequest("bob", "wrong")));
        }
        // The 11th attempt is throttled even with the correct password (window not expired); this stub would not be reached because the throttle check fires first.
        lenient().when(passwordEncoder.matches("right", "$2a$hash")).thenReturn(true);
        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.login(new LoginRequest("bob", "right")));

        assertEquals("COMMON_LOGIN_FAILED", ex.getErrorCode().code());
    }
}
