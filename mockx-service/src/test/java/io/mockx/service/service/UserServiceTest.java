package io.mockx.service.service;

import io.mockx.service.response.user.CreateUserResp;
import io.mockx.common.error.ServiceException;
import io.mockx.service.request.user.CreateUserReq;
import io.mockx.service.request.user.UpdateUserReq;
import io.mockx.service.response.user.PageUserItem;
import io.mockx.service.entity.UserEntity;
import io.mockx.service.entity.enums.UserStatusEnum;
import io.mockx.service.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Collections;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import io.mockx.service.service.security.UserPrincipal;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import io.mockx.service.exception.AdminErrorCodeEnum;
import io.mockx.service.exception.UserErrorCodeEnum;
import io.mockx.service.service.ServerManager;
import io.mockx.service.service.UserService;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock UserRepository userRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock ServerManager serverManager;

    private UserService service() {
        return new UserService(userRepository, passwordEncoder, serverManager);
    }

    private UserEntity user(long id, String role, UserStatusEnum status) {
        UserEntity u = new UserEntity();
        u.setId(id);
        u.setUsername("u" + id);
        u.setRole(role);
        u.setStatus(status);
        return u;
    }

    @Test
    void getByIdOrThrowRejectsMissingUser() {
        when(userRepository.findById(42L)).thenReturn(Optional.empty());

        ServiceException ex = catchThrowableOfType(() -> service().getByIdOrThrow(42L), ServiceException.class);
        assertThat(ex).isNotNull();

        assertThat(ex.getErrorCode()).isEqualTo(UserErrorCodeEnum.USER_NOT_FOUND);
    }

    @Test
    void registerRejectsDuplicateUsername() {
        when(userRepository.countByUsername("dup")).thenReturn(1L);

        ServiceException ex = catchThrowableOfType(() -> service().register("dup", "Str0ngPass!2026", "n"), ServiceException.class);
        assertThat(ex).isNotNull();

        assertThat(ex.getErrorCode()).isEqualTo(UserErrorCodeEnum.USERNAME_EXISTS);
        verify(userRepository, never()).save(any());
    }

    @Test
    void createIgnoresRequestedRoleAndForcesUser() {
        when(userRepository.countByUsername("bob")).thenReturn(0L);
        when(passwordEncoder.encode(any())).thenReturn("$2a$hash");
        when(userRepository.save(any(UserEntity.class))).thenAnswer(invocation -> {
            UserEntity u = invocation.getArgument(0);
            u.setId(9L);
            return u;
        });

        CreateUserResp view = service().create(new CreateUserReq("bob", "Str0ngPass!2026", "Bob", "SUPER"));

        org.mockito.ArgumentCaptor<UserEntity> saved = org.mockito.ArgumentCaptor.forClass(UserEntity.class);
        verify(userRepository, org.mockito.Mockito.times(2)).save(saved.capture());
        assertThat(view.getId()).isEqualTo(9L);
        assertThat(saved.getValue().getRole()).isEqualTo("USER");
        assertThat(saved.getValue().getUsername()).isEqualTo("bob");
        assertThat(saved.getValue().getStatus()).isEqualTo(UserStatusEnum.ENABLED);
    }

    @Test
    void updateKeepsRoleUntouched() {
        when(userRepository.findById(7L)).thenReturn(Optional.of(user(7L, "USER", UserStatusEnum.ENABLED)));
        when(userRepository.save(any(UserEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service().update(7L, new UpdateUserReq("New Name", null));

        ArgumentCaptor<UserEntity> captor = ArgumentCaptor.forClass(UserEntity.class);
        verify(userRepository).save(captor.capture());
        assertThat(captor.getValue().getName()).isEqualTo("New Name");
        assertThat(captor.getValue().getRole()).isEqualTo("USER");
    }

    @Test
    void resetPasswordRejectsMissingUser() {
        when(userRepository.findById(7L)).thenReturn(Optional.empty());

        ServiceException ex = catchThrowableOfType(() -> service().resetPassword(7L, "newpass123"), ServiceException.class);
        assertThat(ex).isNotNull();

        assertThat(ex.getErrorCode()).isEqualTo(UserErrorCodeEnum.USER_NOT_FOUND);
    }

    @Test
    void resetPasswordStoresEncodedValue() {
        when(userRepository.findById(7L)).thenReturn(Optional.of(user(7L, "USER", UserStatusEnum.ENABLED)));
        when(passwordEncoder.encode("newpass123")).thenReturn("$2a$new");
        when(userRepository.save(any(UserEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service().resetPassword(7L, "newpass123");

        ArgumentCaptor<UserEntity> captor = ArgumentCaptor.forClass(UserEntity.class);
        verify(userRepository).save(captor.capture());
        assertThat(captor.getValue().getPassword()).isEqualTo("$2a$new");
    }

    @Test
    void setStatusDisableStopsUserServers() {
        when(userRepository.findById(8L)).thenReturn(Optional.of(user(8L, "USER", UserStatusEnum.ENABLED)));
        when(userRepository.save(any(UserEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service().disable(8L);

        verify(userRepository).save(any(UserEntity.class));
        verify(serverManager).stopAllOfUser(8L);
    }

    @Test
    void pageFiltersByTheTypedStatus() {
        when(userRepository.findByStatus(eq(UserStatusEnum.DISABLED), any(Pageable.class)))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(Collections.emptyList()));

        service().page(1, 10, UserStatusEnum.DISABLED, null);

        verify(userRepository).findByStatus(eq(UserStatusEnum.DISABLED), any(Pageable.class));
    }

    @Test
    void updateAppliesRoleChange() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(new UserPrincipal(1L, "admin", "SUPER"), null));
        when(userRepository.findById(2L)).thenReturn(Optional.of(user(2L, "USER", UserStatusEnum.ENABLED)));

        service().update(2L, new UpdateUserReq("名", "OPS"));

        ArgumentCaptor<UserEntity> saved = ArgumentCaptor.forClass(UserEntity.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getRole()).isEqualTo("OPS");
        SecurityContextHolder.clearContext();
    }

    @Test
    void updateRejectsInvalidRole() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(new UserPrincipal(1L, "admin", "SUPER"), null));
        when(userRepository.findById(2L)).thenReturn(Optional.of(user(2L, "USER", UserStatusEnum.ENABLED)));

        ServiceException ex = catchThrowableOfType(() -> service().update(2L, new UpdateUserReq("名", "ADMIN")), ServiceException.class);
        assertThat(ex.getErrorCode()).isEqualTo(UserErrorCodeEnum.USER_INVALID_ROLE);
        verify(userRepository, never()).save(any());
        SecurityContextHolder.clearContext();
    }

    @Test
    void updateRejectsSelfRoleChange() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(new UserPrincipal(1L, "admin", "SUPER"), null));
        when(userRepository.findById(1L)).thenReturn(Optional.of(user(1L, "SUPER", UserStatusEnum.ENABLED)));

        ServiceException ex = catchThrowableOfType(() -> service().update(1L, new UpdateUserReq("名", "USER")), ServiceException.class);
        assertThat(ex.getErrorCode()).isEqualTo(UserErrorCodeEnum.USER_ROLE_SELF_CHANGE_FORBIDDEN);
        verify(userRepository, never()).save(any());
        SecurityContextHolder.clearContext();
    }

    @Test
    void updateProtectsLastEnabledSuper() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(new UserPrincipal(1L, "ops", "OPS"), null));
        when(userRepository.findById(2L)).thenReturn(Optional.of(user(2L, "SUPER", UserStatusEnum.ENABLED)));
        when(userRepository.countByRoleAndStatusAndIdNot("SUPER", UserStatusEnum.ENABLED, 2L)).thenReturn(0L);

        ServiceException ex = catchThrowableOfType(() -> service().update(2L, new UpdateUserReq("名", "USER")), ServiceException.class);
        assertThat(ex.getErrorCode()).isEqualTo(UserErrorCodeEnum.USER_LAST_SUPER_PROTECTED);
        verify(userRepository, never()).save(any());
        SecurityContextHolder.clearContext();
    }
}
