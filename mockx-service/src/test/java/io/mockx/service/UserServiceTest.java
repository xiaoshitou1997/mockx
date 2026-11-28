package io.mockx.service;

import io.mockx.common.error.ServiceException;
import io.mockx.dto.user.CreateUserRequest;
import io.mockx.dto.user.UpdateUserRequest;
import io.mockx.dto.user.UserView;
import io.mockx.entity.RoleEntity;
import io.mockx.entity.UserEntity;
import io.mockx.enums.UserStatus;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.repository.RoleRepository;
import io.mockx.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * UserService 单测：覆盖账号创建/改角色/改密/启停的失败路径与授权约束
 * （ADMIN 角色不可授予、ADMIN 用户不可被禁用/降权）。
 */
@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock UserRepository userRepository;
    @Mock RoleRepository roleRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock ServerManager serverManager;

    private UserService service() {
        return new UserService(userRepository, passwordEncoder, serverManager, roleRepository);
    }

    private UserEntity user(long id, String role, UserStatus status) {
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

        ServiceException ex = assertThrows(ServiceException.class, () -> service().getByIdOrThrow(42L));

        assertEquals(MockxErrorCodeEnum.USER_NOT_FOUND, ex.getErrorCode());
    }

    @Test
    void registerRejectsDuplicateUsername() {
        when(userRepository.countByUsername("dup")).thenReturn(1L);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service().register("dup", "secret123", "n"));

        assertEquals(MockxErrorCodeEnum.USERNAME_EXISTS, ex.getErrorCode());
        verify(userRepository, never()).save(any());
    }

    @Test
    void createRejectsGrantingAdminRole() {
        when(userRepository.countByUsername("bob")).thenReturn(0L);
        when(passwordEncoder.encode("secret123")).thenReturn("$2a$hash");
        CreateUserRequest request = new CreateUserRequest("bob", "secret123", "Bob", "ADMIN");

        ServiceException ex = assertThrows(ServiceException.class, () -> service().create(request));

        assertEquals(MockxErrorCodeEnum.ADMIN_ROLE_ASSIGN_FORBIDDEN, ex.getErrorCode());
    }

    @Test
    void createRejectsUnknownRole() {
        when(userRepository.countByUsername("bob")).thenReturn(0L);
        when(passwordEncoder.encode(any())).thenReturn("$2a$hash");
        when(roleRepository.findByName("GHOST")).thenReturn(Optional.empty());
        CreateUserRequest request = new CreateUserRequest("bob", "secret123", "Bob", "GHOST");

        ServiceException ex = assertThrows(ServiceException.class, () -> service().create(request));

        assertEquals(MockxErrorCodeEnum.ROLE_NOT_FOUND, ex.getErrorCode());
    }

    @Test
    void createAssignsExistingCustomRole() {
        when(userRepository.countByUsername("bob")).thenReturn(0L);
        when(passwordEncoder.encode(any())).thenReturn("$2a$hash");
        RoleEntity role = new RoleEntity();
        role.setName("OPS");
        when(roleRepository.findByName("OPS")).thenReturn(Optional.of(role));
        when(userRepository.save(any(UserEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserView view = service().create(new CreateUserRequest("bob", "secret123", "Bob", "OPS"));

        assertEquals("OPS", view.getRole());
        assertEquals("bob", view.getUsername());
        assertEquals("ENABLED", view.getStatus());
    }

    @Test
    void updateRejectsChangingAdminAccountRole() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user(1L, "ADMIN", UserStatus.ENABLED)));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service().update(1L, new UpdateUserRequest("Admin", "USER")));

        assertEquals(MockxErrorCodeEnum.ADMIN_ACCOUNT_LOCKED, ex.getErrorCode());
        verify(userRepository, never()).save(any());
    }

    @Test
    void resetPasswordRejectsMissingUser() {
        when(userRepository.findById(7L)).thenReturn(Optional.empty());

        ServiceException ex = assertThrows(ServiceException.class, () -> service().resetPassword(7L, "newpass123"));

        assertEquals(MockxErrorCodeEnum.USER_NOT_FOUND, ex.getErrorCode());
    }

    @Test
    void resetPasswordStoresEncodedValue() {
        when(userRepository.findById(7L)).thenReturn(Optional.of(user(7L, "USER", UserStatus.ENABLED)));
        when(passwordEncoder.encode("newpass123")).thenReturn("$2a$new");
        when(userRepository.save(any(UserEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service().resetPassword(7L, "newpass123");

        ArgumentCaptor<UserEntity> captor = ArgumentCaptor.forClass(UserEntity.class);
        verify(userRepository).save(captor.capture());
        assertEquals("$2a$new", captor.getValue().getPassword());
    }

    @Test
    void setStatusRejectsDisablingAdmin() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user(1L, "ADMIN", UserStatus.ENABLED)));

        ServiceException ex = assertThrows(ServiceException.class, () -> service().setStatus(1L, false));

        assertEquals(MockxErrorCodeEnum.ADMIN_CANNOT_DISABLE, ex.getErrorCode());
        verify(serverManager, never()).stopAllOfUser(any());
    }

    @Test
    void setStatusDisableStopsUserServers() {
        when(userRepository.findById(8L)).thenReturn(Optional.of(user(8L, "USER", UserStatus.ENABLED)));
        when(userRepository.save(any(UserEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserView view = service().setStatus(8L, false);

        assertEquals("DISABLED", view.getStatus());
        verify(serverManager).stopAllOfUser(8L);
    }

    @Test
    void pageRejectsInvalidStatusFilter() {
        ServiceException ex = assertThrows(ServiceException.class, () -> service().page(1, 10, "NOT_A_STATUS"));

        assertEquals(MockxErrorCodeEnum.INVALID_USER_STATUS, ex.getErrorCode());
    }
}
