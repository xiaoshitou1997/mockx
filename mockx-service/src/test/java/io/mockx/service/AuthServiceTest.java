package io.mockx.service;

import io.mockx.common.error.CommonErrorCodeEnum;
import io.mockx.dto.auth.LoginRequest;
import io.mockx.dto.auth.LoginResponse;
import io.mockx.entity.UserEntity;
import io.mockx.enums.UserStatus;
import io.mockx.common.error.ServiceException;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.security.JwtService;
import io.mockx.security.PermissionResolver;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock UserService userService;
    @Mock PasswordEncoder passwordEncoder;
    @Mock JwtService jwtService;
    @Mock PermissionResolver permissionResolver;

    private UserEntity user(String username, UserStatus status) {
        UserEntity u = new UserEntity();
        u.setId(7L); u.setUsername(username); u.setPassword("enc"); u.setName("tester"); u.setRole("ADMIN"); u.setStatus(status);
        return u;
    }

    @Test
    void loginSucceedsWithValidCredentials() {
        UserEntity u = user("alice", UserStatus.ENABLED);
        when(userService.getByUsername("alice")).thenReturn(u);
        when(passwordEncoder.matches("secret", "enc")).thenReturn(true);
        when(jwtService.generate(7L, "alice", "ADMIN")).thenReturn("token-1");
        when(permissionResolver.resolveGlobal(anyString())).thenReturn(java.util.Collections.emptySet());

        LoginResponse response = new AuthService(userService, passwordEncoder, jwtService, permissionResolver)
                .login(new LoginRequest("alice", "secret"));

        assertEquals("token-1", response.getToken());
        assertEquals(7L, response.getUserId());
        assertEquals("ADMIN", response.getRole());
    }

    @Test
    void loginFailsWhenUserMissing() {
        when(userService.getByUsername("ghost")).thenReturn(null);
        ServiceException e = assertThrows(ServiceException.class,
                () -> new AuthService(userService, passwordEncoder, jwtService, permissionResolver).login(new LoginRequest("ghost", "x")));
        assertEquals(CommonErrorCodeEnum.COMMON_LOGIN_FAILED, e.getErrorCode());
    }

    @Test
    void loginFailsWhenPasswordWrong() {
        UserEntity u = user("alice", UserStatus.ENABLED);
        when(userService.getByUsername("alice")).thenReturn(u);
        when(passwordEncoder.matches("bad", "enc")).thenReturn(false);
        ServiceException e = assertThrows(ServiceException.class,
                () -> new AuthService(userService, passwordEncoder, jwtService, permissionResolver).login(new LoginRequest("alice", "bad")));
        assertEquals(CommonErrorCodeEnum.COMMON_LOGIN_FAILED, e.getErrorCode());
    }

    @Test
    void loginRejectsDisabledUser() {
        UserEntity u = user("bob", UserStatus.DISABLED);
        when(userService.getByUsername("bob")).thenReturn(u);
        when(passwordEncoder.matches("pass", "enc")).thenReturn(true);
        ServiceException e = assertThrows(ServiceException.class,
                () -> new AuthService(userService, passwordEncoder, jwtService, permissionResolver).login(new LoginRequest("bob", "pass")));
        assertEquals(MockxErrorCodeEnum.USER_DISABLED, e.getErrorCode());
    }
}