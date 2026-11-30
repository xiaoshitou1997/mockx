package io.mockx.service;

import io.mockx.common.error.ServiceException;
import io.mockx.config.AdminProperties;
import io.mockx.config.AppProperties;
import io.mockx.config.E2eProperties;
import io.mockx.dto.auth.LoginRequest;
import io.mockx.entity.UserEntity;
import io.mockx.enums.UserStatus;
import io.mockx.security.JwtService;
import io.mockx.security.OidcSessionService;
import io.mockx.security.PermissionResolver;
import io.mockx.security.TokenBlacklistService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
        AdminProperties adminProperties = new AdminProperties();
        adminProperties.setUsername("bob");
        E2eProperties e2eProperties = new E2eProperties();
        e2eProperties.setEnabled(false);
        AppProperties appProperties = new AppProperties();
        appProperties.setBaseUrl("http://localhost:5173");
        return new AuthService(userService, passwordEncoder, jwtService, permissionResolver,
                oidcSessionService, tokenBlacklistService, appProperties, permissionTreeService,
                adminProperties, e2eProperties);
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
        ServiceException ex = catchThrowableOfType(
                () -> service().login(new LoginRequest("ghost", "whatever")), ServiceException.class);

        assertThat(ex.getErrorCode().code()).isEqualTo("COMMON_LOGIN_FAILED");
    }

    @Test
    void loginRejectsWrongPasswordWithGenericFailure() {
        when(userService.findByUsername("bob")).thenReturn(user("bob", "$2a$hash", UserStatus.ENABLED));
        when(passwordEncoder.matches("wrong", "$2a$hash")).thenReturn(false);

        ServiceException ex = catchThrowableOfType(
                () -> service().login(new LoginRequest("bob", "wrong")), ServiceException.class);

        assertThat(ex.getErrorCode().code()).isEqualTo("COMMON_LOGIN_FAILED");
    }

    @Test
    void loginRejectsDisabledAccountWithTheSameGenericFailure() {
        when(userService.findByUsername("bob")).thenReturn(user("bob", "$2a$hash", UserStatus.DISABLED));
        when(passwordEncoder.matches("right", "$2a$hash")).thenReturn(true);

        ServiceException ex = catchThrowableOfType(
                () -> service().login(new LoginRequest("bob", "right")), ServiceException.class);

        assertThat(ex.getErrorCode().code()).isEqualTo("COMMON_LOGIN_FAILED");
    }

    @Test
    void loginSucceedsAndIssuesToken() {
        UserEntity enabled = user("bob", "$2a$hash", UserStatus.ENABLED);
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
        when(userService.findByUsername("bob")).thenReturn(user("bob", "$2a$hash", UserStatus.ENABLED));
        when(passwordEncoder.matches("wrong", "$2a$hash")).thenReturn(false);
        AuthService service = service();

        for (int i = 0; i < 10; i++) {
            catchThrowableOfType(() -> service.login(new LoginRequest("bob", "wrong")), ServiceException.class);
        }
        lenient().when(passwordEncoder.matches("right", "$2a$hash")).thenReturn(true);
        ServiceException ex = catchThrowableOfType(
                () -> service.login(new LoginRequest("bob", "right")), ServiceException.class);

        assertThat(ex.getErrorCode().code()).isEqualTo("COMMON_LOGIN_FAILED");
    }

    @Test
    void e2eTokenRequiresEnabledChannelAndMatchingPassword() {
        ServiceException disabled = catchThrowableOfType(
                () -> service().issueE2eToken("channel-pass", "bob"), ServiceException.class);
        assertThat(disabled.getErrorCode().code()).isEqualTo("COMMON_UNAUTHORIZED");
    }

    @Test
    void e2eTokenIssuedForEnabledAccountWhenChannelMatches() {
        E2eProperties props = new E2eProperties();
        props.setEnabled(true);
        props.setUsername("e2e");
        props.setPassword("channel-pass");
        AdminProperties adminProps = new AdminProperties();
        adminProps.setUsername("bob");
        AppProperties appProps = new AppProperties();
        appProps.setBaseUrl("http://localhost:5173");
        AuthService service = new AuthService(userService, passwordEncoder, jwtService, permissionResolver,
                oidcSessionService, tokenBlacklistService, appProps, permissionTreeService, adminProps, props);
        when(userService.findByUsername("alice")).thenReturn(user("alice", "$2a$hash", UserStatus.ENABLED));
        when(jwtService.generate(1L, "alice", "USER")).thenReturn("jwt-token");
        when(permissionResolver.resolveGlobal("USER")).thenReturn(Collections.emptySet());

        var response = service.issueE2eToken("channel-pass", "alice");

        assertThat(response.getToken()).isEqualTo("jwt-token");
        ServiceException wrong = catchThrowableOfType(
                () -> service.issueE2eToken("wrong-pass", "alice"), ServiceException.class);
        assertThat(wrong.getErrorCode().code()).isEqualTo("COMMON_UNAUTHORIZED");
    }

    @Test
    void loginRejectsNonSeededAccountRegardlessOfFederation() {
        ServiceException ex = catchThrowableOfType(
                () -> service().login(new LoginRequest("alice", "right")), ServiceException.class);

        assertThat(ex.getErrorCode().code()).isEqualTo("COMMON_LOGIN_FAILED");
        verify(userService, never()).findByUsername("alice");
    }
}
