package io.mockx.service.service;

import io.mockx.service.response.user.CreateUserResponse;
import io.mockx.common.error.ServiceException;
import io.mockx.service.request.user.CreateUserRequest;
import io.mockx.service.request.user.UpdateUserRequest;
import io.mockx.service.response.user.PageUserResponseItem;
import io.mockx.service.entity.RoleEntity;
import io.mockx.service.entity.UserEntity;
import io.mockx.service.enums.UserStatusEnum;
import io.mockx.service.repository.RoleRepository;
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
import io.mockx.service.exception.AdminErrorCodeEnum;
import io.mockx.service.exception.RoleErrorCodeEnum;
import io.mockx.service.exception.UserErrorCodeEnum;
import io.mockx.service.service.ServerManager;
import io.mockx.service.service.UserService;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock UserRepository userRepository;
    @Mock RoleRepository roleRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock ServerManager serverManager;

    private UserService service() {
        return new UserService(userRepository, passwordEncoder, serverManager, roleRepository);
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

        ServiceException ex = catchThrowableOfType(() -> service().register("dup", "secret123", "n"), ServiceException.class);
        assertThat(ex).isNotNull();

        assertThat(ex.getErrorCode()).isEqualTo(UserErrorCodeEnum.USERNAME_EXISTS);
        verify(userRepository, never()).save(any());
    }

    @Test
    void createRejectsGrantingAdminRole() {
        when(userRepository.countByUsername("bob")).thenReturn(0L);
        when(passwordEncoder.encode("secret123")).thenReturn("$2a$hash");
        CreateUserRequest request = new CreateUserRequest("bob", "secret123", "Bob", "ADMIN");

        ServiceException ex = catchThrowableOfType(() -> service().create(request), ServiceException.class);
        assertThat(ex).isNotNull();

        assertThat(ex.getErrorCode()).isEqualTo(AdminErrorCodeEnum.ADMIN_ROLE_ASSIGN_FORBIDDEN);
    }

    @Test
    void createRejectsUnknownRole() {
        when(userRepository.countByUsername("bob")).thenReturn(0L);
        when(passwordEncoder.encode(any())).thenReturn("$2a$hash");
        when(roleRepository.findByName("GHOST")).thenReturn(Optional.empty());
        CreateUserRequest request = new CreateUserRequest("bob", "secret123", "Bob", "GHOST");

        ServiceException ex = catchThrowableOfType(() -> service().create(request), ServiceException.class);
        assertThat(ex).isNotNull();

        assertThat(ex.getErrorCode()).isEqualTo(RoleErrorCodeEnum.ROLE_NOT_FOUND);
    }

    @Test
    void createAssignsExistingCustomRole() {
        when(userRepository.countByUsername("bob")).thenReturn(0L);
        when(passwordEncoder.encode(any())).thenReturn("$2a$hash");
        RoleEntity role = new RoleEntity();
        role.setName("OPS");
        when(roleRepository.findByName("OPS")).thenReturn(Optional.of(role));
        when(userRepository.save(any(UserEntity.class))).thenAnswer(invocation -> {
            UserEntity u = invocation.getArgument(0);
            u.setId(9L);
            return u;
        });

        CreateUserResponse view = service().create(new CreateUserRequest("bob", "secret123", "Bob", "OPS"));

        assertThat(view.getId()).isEqualTo(9L);
        org.mockito.ArgumentCaptor<UserEntity> saved = org.mockito.ArgumentCaptor.forClass(UserEntity.class);
        verify(userRepository, org.mockito.Mockito.times(2)).save(saved.capture());
        assertThat(saved.getValue().getRole()).isEqualTo("OPS");
        assertThat(saved.getValue().getUsername()).isEqualTo("bob");
        assertThat(saved.getValue().getStatus()).isEqualTo(UserStatusEnum.ENABLED);
    }

    @Test
    void updateRejectsChangingAdminAccountRole() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user(1L, "ADMIN", UserStatusEnum.ENABLED)));

        ServiceException ex = catchThrowableOfType(() -> service().update(1L, new UpdateUserRequest("Admin", "USER")), ServiceException.class);
        assertThat(ex).isNotNull();

        assertThat(ex.getErrorCode()).isEqualTo(AdminErrorCodeEnum.ADMIN_ACCOUNT_LOCKED);
        verify(userRepository, never()).save(any());
    }

    @Test
    void resetPasswordRejectsMissingUser() {
        when(userRepository.findById(7L)).thenReturn(Optional.empty());

        ServiceException ex = catchThrowableOfType(() -> service().resetPassword(7L, "newpass123"), ServiceException.class);
        assertThat(ex).isNotNull();

        assertThat(ex.getErrorCode()).isEqualTo(UserErrorCodeEnum.USER_NOT_FOUND);
    }

    @Test
    void resetPasswordRejectsAdminAccount() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user(1L, "ADMIN", UserStatusEnum.ENABLED)));

        ServiceException ex = catchThrowableOfType(() -> service().resetPassword(1L, "newpass123"), ServiceException.class);

        assertThat(ex).isNotNull();
        assertThat(ex.getErrorCode()).isEqualTo(AdminErrorCodeEnum.ADMIN_PASSWORD_RESET_FORBIDDEN);
        verify(userRepository, never()).save(any());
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
    void setStatusRejectsDisablingAdmin() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user(1L, "ADMIN", UserStatusEnum.ENABLED)));

        ServiceException ex = catchThrowableOfType(() -> service().disable(1L), ServiceException.class);
        assertThat(ex).isNotNull();

        assertThat(ex.getErrorCode()).isEqualTo(AdminErrorCodeEnum.ADMIN_CANNOT_DISABLE);
        verify(serverManager, never()).stopAllOfUser(any());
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
}
