package io.mockx.service.service;

import io.mockx.common.error.ServiceException;
import io.mockx.service.config.AppProperties;
import io.mockx.service.request.auth.LoginRequest;
import io.mockx.service.entity.UserEntity;
import io.mockx.service.enums.UserStatusEnum;
import io.mockx.service.security.JwtService;
import io.mockx.service.security.OidcSessionService;
import io.mockx.service.security.PermissionResolver;
import io.mockx.service.security.TokenBlacklistService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;
import io.mockx.common.error.CommonErrorCodeEnum;
import io.mockx.service.service.AuthService;
import io.mockx.service.service.PermissionTreeService;
import io.mockx.service.service.UserService;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock UserService userService;
    @Mock PasswordEncoder passwordEncoder;
    @Mock JwtService jwtService;
    @Mock PermissionResolver permissionResolver;
    @Mock OidcSessionService oidcSessionService;
    @Mock TokenBlacklistService tokenBlacklistService;
    @Mock PermissionTreeService permissionTreeService;

    private AuthService service() {
        AppProperties appProperties = new AppProperties();
        appProperties.setBaseUrl("http://localhost:5173");
        return new AuthService(userService, passwordEncoder, jwtService, permissionResolver,
                oidcSessionService, tokenBlacklistService, appProperties, permissionTreeService);
    }

    private UserEntity user(String username, String passwordHash, UserStatusEnum status) {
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
        ServiceException ex = catchThrowableOfType(
                () -> service().login(new LoginRequest("ghost", "whatever")), ServiceException.class);

        assertThat(ex.getErrorCode().getCode()).isEqualTo(CommonErrorCodeEnum.COMMON_LOGIN_FAILED.getCode());
    }

    @Test
    void loginRejectsWrongPasswordWithGenericFailure() {
        when(userService.findByUsername("bob")).thenReturn(user("bob", "$2a$hash", UserStatusEnum.ENABLED));
        when(passwordEncoder.matches("wrong", "$2a$hash")).thenReturn(false);

        ServiceException ex = catchThrowableOfType(
                () -> service().login(new LoginRequest("bob", "wrong")), ServiceException.class);

        assertThat(ex.getErrorCode().getCode()).isEqualTo(CommonErrorCodeEnum.COMMON_LOGIN_FAILED.getCode());
    }

    @Test
    void loginRejectsDisabledAccountWithTheSameGenericFailure() {
        when(userService.findByUsername("bob")).thenReturn(user("bob", "$2a$hash", UserStatusEnum.DISABLED));
        when(passwordEncoder.matches("right", "$2a$hash")).thenReturn(true);

        ServiceException ex = catchThrowableOfType(
                () -> service().login(new LoginRequest("bob", "right")), ServiceException.class);

        assertThat(ex.getErrorCode().getCode()).isEqualTo(CommonErrorCodeEnum.COMMON_LOGIN_FAILED.getCode());
    }

    @Test
    void loginSucceedsAndIssuesToken() {
        UserEntity enabled = user("bob", "$2a$hash", UserStatusEnum.ENABLED);
        when(userService.findByUsername("bob")).thenReturn(enabled);
        when(passwordEncoder.matches("right", "$2a$hash")).thenReturn(true);
        when(jwtService.generate(1L, "bob", "USER")).thenReturn("jwt-token");
        when(permissionResolver.resolveGlobal("USER")).thenReturn(Collections.emptySet());

        var response = service().login(new LoginRequest("bob", "right"));

        assertThat(response.getToken()).isEqualTo("jwt-token");
        assertThat(response.getUsername()).isEqualTo("bob");
    }

    @Test
    void loginThrottlesAfterRepeatedFailures() {
        when(userService.findByUsername("bob")).thenReturn(user("bob", "$2a$hash", UserStatusEnum.ENABLED));
        when(passwordEncoder.matches("wrong", "$2a$hash")).thenReturn(false);
        AuthService service = service();

        for (int i = 0; i < 10; i++) {
            catchThrowableOfType(() -> service.login(new LoginRequest("bob", "wrong")), ServiceException.class);
        }
        lenient().when(passwordEncoder.matches("right", "$2a$hash")).thenReturn(true);
        ServiceException ex = catchThrowableOfType(
                () -> service.login(new LoginRequest("bob", "right")), ServiceException.class);

        assertThat(ex.getErrorCode().getCode()).isEqualTo(CommonErrorCodeEnum.COMMON_LOGIN_FAILED.getCode());
    }
}
