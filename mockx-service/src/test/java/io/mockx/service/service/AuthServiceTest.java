package io.mockx.service.service;

import io.mockx.common.error.ServiceException;
import io.mockx.service.request.auth.LoginReq;
import io.mockx.service.request.auth.RegisterReq;
import io.mockx.service.entity.UserEntity;
import io.mockx.service.entity.WorkspaceEntity;
import io.mockx.service.entity.enums.AuditActionEnum;
import io.mockx.service.entity.enums.AuditResourceTypeEnum;
import io.mockx.service.entity.enums.UserStatusEnum;
import io.mockx.service.exception.UserErrorCodeEnum;
import io.mockx.service.repository.WorkspaceRepository;
import io.mockx.service.service.security.JwtService;
import io.mockx.service.service.security.TokenBlacklistService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import io.mockx.common.error.CommonErrorCodeEnum;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock UserService userService;
    @Mock PasswordEncoder passwordEncoder;
    @Mock JwtService jwtService;
    @Mock TokenBlacklistService tokenBlacklistService;
    @Mock SettingsService settingsService;
    @Mock WorkspaceRepository workspaceRepository;
    @Mock AuditLogService auditLogService;

    private AuthService service() {
        return new AuthService(userService, passwordEncoder, jwtService, tokenBlacklistService,
                settingsService, workspaceRepository, auditLogService);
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
                () -> service().login(new LoginReq("ghost", "whatever")), ServiceException.class);

        assertThat(ex.getErrorCode().getCode()).isEqualTo(CommonErrorCodeEnum.COMMON_LOGIN_FAILED.getCode());
    }

    @Test
    void loginRejectsWrongPasswordWithGenericFailure() {
        when(userService.findByUsername("bob")).thenReturn(user("bob", "$2a$hash", UserStatusEnum.ENABLED));
        when(passwordEncoder.matches("wrong", "$2a$hash")).thenReturn(false);

        ServiceException ex = catchThrowableOfType(
                () -> service().login(new LoginReq("bob", "wrong")), ServiceException.class);

        assertThat(ex.getErrorCode().getCode()).isEqualTo(CommonErrorCodeEnum.COMMON_LOGIN_FAILED.getCode());
    }

    @Test
    void loginRejectsDisabledAccountWithTheSameGenericFailure() {
        when(userService.findByUsername("bob")).thenReturn(user("bob", "$2a$hash", UserStatusEnum.DISABLED));
        when(passwordEncoder.matches("right", "$2a$hash")).thenReturn(true);

        ServiceException ex = catchThrowableOfType(
                () -> service().login(new LoginReq("bob", "right")), ServiceException.class);

        assertThat(ex.getErrorCode().getCode()).isEqualTo(CommonErrorCodeEnum.COMMON_LOGIN_FAILED.getCode());
    }

    @Test
    void loginSucceedsAndIssuesToken() {
        UserEntity enabled = user("bob", "$2a$hash", UserStatusEnum.ENABLED);
        when(userService.findByUsername("bob")).thenReturn(enabled);
        when(passwordEncoder.matches("right", "$2a$hash")).thenReturn(true);
        when(jwtService.generate(1L, "bob", "USER")).thenReturn("jwt-token");

        var response = service().login(new LoginReq("bob", "right"));

        assertThat(response.getToken()).isEqualTo("jwt-token");
        assertThat(response.getUsername()).isEqualTo("bob");
    }

    @Test
    void loginThrottlesAfterRepeatedFailures() {
        when(userService.findByUsername("bob")).thenReturn(user("bob", "$2a$hash", UserStatusEnum.ENABLED));
        when(passwordEncoder.matches("wrong", "$2a$hash")).thenReturn(false);
        AuthService service = service();

        for (int i = 0; i < 10; i++) {
            catchThrowableOfType(() -> service.login(new LoginReq("bob", "wrong")), ServiceException.class);
        }
        lenient().when(passwordEncoder.matches("right", "$2a$hash")).thenReturn(true);
        ServiceException ex = catchThrowableOfType(
                () -> service.login(new LoginReq("bob", "right")), ServiceException.class);

        assertThat(ex.getErrorCode().getCode()).isEqualTo(CommonErrorCodeEnum.COMMON_LOGIN_FAILED.getCode());
    }

    // ==== 自助注册（平台设计 D2 批）====

    private RegisterReq registerReq() {
        return new RegisterReq("newbie", "Str0ngPass!2026", "新手");
    }

    @Test
    void registerCreatesUserWorkspaceAndAudit() {
        when(settingsService.registrationEnabled()).thenReturn(true);
        when(userService.register("newbie", "Str0ngPass!2026", "新手")).thenReturn(user("newbie", "$2a$hash", UserStatusEnum.ENABLED));
        when(jwtService.generate(1L, "newbie", "USER")).thenReturn("jwt-token");

        var response = service().register(registerReq());

        assertThat(response.getToken()).isEqualTo("jwt-token");
        assertThat(response.getUsername()).isEqualTo("newbie");
        ArgumentCaptor<WorkspaceEntity> captor = ArgumentCaptor.forClass(WorkspaceEntity.class);
        verify(workspaceRepository).save(captor.capture());
        assertThat(captor.getValue().getName()).isEqualTo("default");
        assertThat(captor.getValue().getUserId()).isEqualTo(1L);
        // mock 环境无 JPA 回填，save 后 id 仍为 null——语义由 captor 断言承载；匿名链走 recordRegister 专用通道
        verify(auditLogService).recordRegister(isNull(), eq(1L), eq("newbie"));
    }

    @Test
    void registerRejectedWhenRegistrationDisabled() {
        when(settingsService.registrationEnabled()).thenReturn(false);

        ServiceException ex = catchThrowableOfType(
                () -> service().register(registerReq()), ServiceException.class);

        assertThat(ex.getErrorCode().getCode()).isEqualTo(UserErrorCodeEnum.USER_REGISTRATION_DISABLED.getCode());
        verify(userService, never()).register(any(), any(), any());
        verify(workspaceRepository, never()).save(any());
    }

    @Test
    void registerRejectsDuplicateUsernameBeforeWorkspaceCreation() {
        when(settingsService.registrationEnabled()).thenReturn(true);
        // Asserts.fail 是 throw 语义，不能作为 thenThrow 的立即求值参数，须延迟到调用时
        when(userService.register(any(), any(), any())).thenAnswer(invocation -> {
            throw io.mockx.common.error.Asserts.fail(UserErrorCodeEnum.USERNAME_EXISTS);
        });

        ServiceException ex = catchThrowableOfType(
                () -> service().register(registerReq()), ServiceException.class);

        assertThat(ex.getErrorCode().getCode()).isEqualTo(UserErrorCodeEnum.USERNAME_EXISTS.getCode());
        verify(workspaceRepository, never()).save(any());
        verify(auditLogService, never()).record(any(), any(), any(), any(), any());
    }
}
