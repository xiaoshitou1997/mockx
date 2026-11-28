package io.mockx.service;

import io.mockx.common.error.ServiceException;
import io.mockx.dto.role.RoleView;
import io.mockx.dto.role.UpdateRolePermissionsRequest;
import io.mockx.entity.PermissionEntity;
import io.mockx.entity.RoleEntity;
import io.mockx.enums.Permission;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.repository.PermissionRepository;
import io.mockx.repository.RoleRepository;
import io.mockx.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * RoleService 单测：RBAC 核心的引用保护与系统角色锁定语义
 * （删除保护、重命名悬空防护、ADMIN 权限集不可改、非法权限码拒绝）。
 */
@ExtendWith(MockitoExtension.class)
class RoleServiceTest {

    @Mock RoleRepository roleRepository;
    @Mock PermissionRepository permissionRepository;
    @Mock UserRepository userRepository;

    private RoleService service() {
        return new RoleService(roleRepository, permissionRepository, userRepository);
    }

    private RoleEntity role(long id, String name, boolean system) {
        RoleEntity r = new RoleEntity();
        r.setId(id);
        r.setName(name);
        r.setSystem(system);
        r.setPermissions(new HashSet<>());
        return r;
    }

    private PermissionEntity permission(Permission code) {
        PermissionEntity p = new PermissionEntity();
        p.setCode(code);
        return p;
    }

    private UpdateRolePermissionsRequest requestOf(String... codes) {
        UpdateRolePermissionsRequest request = new UpdateRolePermissionsRequest();
        request.setPermissions(Arrays.asList(codes));
        return request;
    }

    @Test
    void createRejectsBlankName() {
        ServiceException ex = assertThrows(ServiceException.class,
                () -> service().create("   ", null, Collections.emptyList()));

        assertEquals("COMMON_PARAM_INVALID", ex.getErrorCode().code());
    }

    @Test
    void createRejectsDuplicateRoleName() {
        when(roleRepository.findByName("OPS")).thenReturn(Optional.of(role(1L, "OPS", false)));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service().create("OPS", null, Collections.emptyList()));

        assertEquals(MockxErrorCodeEnum.ROLE_NAME_EXISTS, ex.getErrorCode());
    }

    @Test
    void createRejectsUnknownPermissionCode() {
        when(roleRepository.findByName("OPS")).thenReturn(Optional.empty());

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service().create("OPS", null, Collections.singletonList("NOT_A_PERMISSION")));

        assertEquals(MockxErrorCodeEnum.INVALID_PERMISSION_CODE, ex.getErrorCode());
        verify(roleRepository, never()).save(any());
    }

    @Test
    void createRejectsPartiallyResolvedPermissions() {
        when(roleRepository.findByName("OPS")).thenReturn(Optional.empty());
        // 请求 2 个权限，库里只命中 1 个：必须整体拒绝，不能静默降级
        when(permissionRepository.findByCodeIn(anySet()))
                .thenReturn(Collections.singletonList(permission(Permission.SERVER_LIST)));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service().create("OPS", null, Arrays.asList("SERVER_LIST", "ROLE_UPDATE")));

        assertEquals(MockxErrorCodeEnum.INVALID_PERMISSION_CODE, ex.getErrorCode());
    }

    @Test
    void renameRejectsSystemRole() {
        when(roleRepository.findById(1L)).thenReturn(Optional.of(role(1L, "ADMIN", true)));

        ServiceException ex = assertThrows(ServiceException.class, () -> service().rename(1L, "ADMIN2", null));

        assertEquals(MockxErrorCodeEnum.ROLE_SYSTEM_LOCKED, ex.getErrorCode());
    }

    @Test
    void renameRejectsRoleInUse() {
        when(roleRepository.findById(2L)).thenReturn(Optional.of(role(2L, "OPS", false)));
        when(userRepository.countByRole("OPS")).thenReturn(3L);

        ServiceException ex = assertThrows(ServiceException.class, () -> service().rename(2L, "OPS2", null));

        assertEquals(MockxErrorCodeEnum.ROLE_IN_USE, ex.getErrorCode());
        verify(roleRepository, never()).save(any());
    }

    @Test
    void renameRejectsCollidingName() {
        when(roleRepository.findById(2L)).thenReturn(Optional.of(role(2L, "OPS", false)));
        when(userRepository.countByRole("OPS")).thenReturn(0L);
        when(roleRepository.findByName("OPS2")).thenReturn(Optional.of(role(3L, "OPS2", false)));

        ServiceException ex = assertThrows(ServiceException.class, () -> service().rename(2L, "OPS2", null));

        assertEquals(MockxErrorCodeEnum.ROLE_NAME_EXISTS, ex.getErrorCode());
    }

    @Test
    void deleteRejectsSystemRole() {
        when(roleRepository.findById(1L)).thenReturn(Optional.of(role(1L, "USER", true)));

        ServiceException ex = assertThrows(ServiceException.class, () -> service().delete(1L));

        assertEquals(MockxErrorCodeEnum.ROLE_SYSTEM_LOCKED, ex.getErrorCode());
        verify(roleRepository, never()).delete(any());
    }

    @Test
    void deleteRejectsReferencedRole() {
        when(roleRepository.findById(2L)).thenReturn(Optional.of(role(2L, "OPS", false)));
        when(userRepository.countByRole("OPS")).thenReturn(1L);

        ServiceException ex = assertThrows(ServiceException.class, () -> service().delete(2L));

        assertEquals(MockxErrorCodeEnum.ROLE_IN_USE, ex.getErrorCode());
        verify(roleRepository, never()).delete(any());
    }

    @Test
    void deleteRemovesUnreferencedCustomRole() {
        RoleEntity custom = role(2L, "OPS", false);
        when(roleRepository.findById(2L)).thenReturn(Optional.of(custom));
        when(userRepository.countByRole("OPS")).thenReturn(0L);

        service().delete(2L);

        verify(roleRepository).delete(custom);
    }

    @Test
    void updatePermissionsRejectsAdminRole() {
        when(roleRepository.findById(1L)).thenReturn(Optional.of(role(1L, "ADMIN", true)));
        UpdateRolePermissionsRequest request = requestOf(Permission.SERVER_LIST.name());

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service().updatePermissions(1L, request));

        assertEquals(MockxErrorCodeEnum.ROLE_PERMISSIONS_LOCKED, ex.getErrorCode());
    }

    @Test
    void updatePermissionsRejectsUnknownCode() {
        when(roleRepository.findById(2L)).thenReturn(Optional.of(role(2L, "OPS", false)));
        UpdateRolePermissionsRequest request = requestOf("GHOST_PERMISSION");

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service().updatePermissions(2L, request));

        assertEquals(MockxErrorCodeEnum.INVALID_PERMISSION_CODE, ex.getErrorCode());
    }

    @Test
    void permissionsListsFullEnum() {
        List<String> codes = service().permissions();

        assertTrue(codes.contains(Permission.SERVER_LIST.name()));
        assertTrue(codes.contains(Permission.ROLE_UPDATE.name()));
        assertFalse(codes.isEmpty());
        assertEquals(Permission.values().length, codes.size());
    }

    @Test
    void listMapsRolesToViews() {
        RoleEntity r = role(5L, "OPS", false);
        r.setDescription("ops team");
        when(roleRepository.findAll()).thenReturn(Collections.singletonList(r));

        List<RoleView> views = service().list();

        assertEquals(1, views.size());
        assertEquals("OPS", views.get(0).getName());
    }
}
