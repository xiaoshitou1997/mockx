package io.mockx.service.service;

import io.mockx.service.response.role.ListRoleResponse;
import io.mockx.common.error.ServiceException;
import io.mockx.service.request.role.CreateRoleRequest;
import io.mockx.service.response.role.ListRoleResponseItem;
import io.mockx.service.request.role.UpdateRolePermissionsRequest;
import io.mockx.service.entity.PermissionEntity;
import io.mockx.service.entity.RoleEntity;
import io.mockx.service.enums.PermissionNodeTypeEnum;
import io.mockx.service.repository.PermissionRepository;
import io.mockx.service.repository.RoleRepository;
import io.mockx.service.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import jakarta.validation.Validation;
import jakarta.validation.Validator;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import io.mockx.service.exception.RoleErrorCodeEnum;
import io.mockx.service.service.RoleService;

@ExtendWith(MockitoExtension.class)
class RoleServiceTest {

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    private static final String SERVER_LIST = "server:list";

    private static final String ROLE_UPDATE = "role:list:update";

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

    private PermissionEntity permission(String code) {
        PermissionEntity p = new PermissionEntity();
        p.setCode(code);
        p.setNodeType(PermissionNodeTypeEnum.ACTION);
        return p;
    }

    private UpdateRolePermissionsRequest requestOf(String... codes) {
        UpdateRolePermissionsRequest request = new UpdateRolePermissionsRequest();
        request.setPermissionCodes(Arrays.asList(codes));
        return request;
    }

    @Test
    void createCarrierRejectsBlankName() {
        CreateRoleRequest request = new CreateRoleRequest();
        request.setName("   ");

        assertThat(VALIDATOR.validate(request)).isNotEmpty();
    }

    @Test
    void createRejectsDuplicateRoleName() {
        when(roleRepository.findByName("OPS")).thenReturn(Optional.of(role(1L, "OPS", false)));

        ServiceException ex = catchThrowableOfType(
                () -> service().create("OPS", null, Collections.emptyList()), ServiceException.class);

        assertThat(ex.getErrorCode()).isEqualTo(RoleErrorCodeEnum.ROLE_NAME_EXISTS);
    }

    @Test
    void createRejectsUnknownPermissionCode() {
        when(roleRepository.findByName("OPS")).thenReturn(Optional.empty());

        ServiceException ex = catchThrowableOfType(
                () -> service().create("OPS", null, Collections.singletonList("NOT_A_PERMISSION")),
                ServiceException.class);

        assertThat(ex.getErrorCode()).isEqualTo(RoleErrorCodeEnum.INVALID_PERMISSION_CODE);
        verify(roleRepository, never()).save(any());
    }

    @Test
    void createRejectsPartiallyResolvedPermissions() {
        when(roleRepository.findByName("OPS")).thenReturn(Optional.empty());
        when(permissionRepository.findByCodeIn(anySet()))
                .thenReturn(Collections.singletonList(permission(SERVER_LIST)));

        ServiceException ex = catchThrowableOfType(
                () -> service().create("OPS", null, Arrays.asList(SERVER_LIST, ROLE_UPDATE)), ServiceException.class);

        assertThat(ex.getErrorCode()).isEqualTo(RoleErrorCodeEnum.INVALID_PERMISSION_CODE);
    }

    @Test
    void renameRejectsSystemRole() {
        when(roleRepository.findById(1L)).thenReturn(Optional.of(role(1L, "ADMIN", true)));

        ServiceException ex = catchThrowableOfType(() -> service().rename(1L, "ADMIN2", null), ServiceException.class);

        assertThat(ex.getErrorCode()).isEqualTo(RoleErrorCodeEnum.ROLE_SYSTEM_LOCKED);
    }

    @Test
    void renameRejectsRoleInUse() {
        when(roleRepository.findById(2L)).thenReturn(Optional.of(role(2L, "OPS", false)));
        when(userRepository.countByRole("OPS")).thenReturn(3L);

        ServiceException ex = catchThrowableOfType(() -> service().rename(2L, "OPS2", null), ServiceException.class);

        assertThat(ex.getErrorCode()).isEqualTo(RoleErrorCodeEnum.ROLE_IN_USE);
        verify(roleRepository, never()).save(any());
    }

    @Test
    void renameRejectsCollidingName() {
        when(roleRepository.findById(2L)).thenReturn(Optional.of(role(2L, "OPS", false)));
        when(userRepository.countByRole("OPS")).thenReturn(0L);
        when(roleRepository.findByName("OPS2")).thenReturn(Optional.of(role(3L, "OPS2", false)));

        ServiceException ex = catchThrowableOfType(() -> service().rename(2L, "OPS2", null), ServiceException.class);

        assertThat(ex.getErrorCode()).isEqualTo(RoleErrorCodeEnum.ROLE_NAME_EXISTS);
    }

    @Test
    void deleteRejectsSystemRole() {
        when(roleRepository.findById(1L)).thenReturn(Optional.of(role(1L, "USER", true)));

        ServiceException ex = catchThrowableOfType(() -> service().delete(1L), ServiceException.class);

        assertThat(ex.getErrorCode()).isEqualTo(RoleErrorCodeEnum.ROLE_SYSTEM_LOCKED);
        verify(roleRepository, never()).delete(any());
    }

    @Test
    void deleteRejectsReferencedRole() {
        when(roleRepository.findById(2L)).thenReturn(Optional.of(role(2L, "OPS", false)));
        when(userRepository.countByRole("OPS")).thenReturn(1L);

        ServiceException ex = catchThrowableOfType(() -> service().delete(2L), ServiceException.class);

        assertThat(ex.getErrorCode()).isEqualTo(RoleErrorCodeEnum.ROLE_IN_USE);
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
        UpdateRolePermissionsRequest request = requestOf(SERVER_LIST);

        ServiceException ex = catchThrowableOfType(
                () -> service().updatePermissions(1L, request), ServiceException.class);

        assertThat(ex.getErrorCode()).isEqualTo(RoleErrorCodeEnum.ROLE_PERMISSIONS_LOCKED);
    }

    @Test
    void updatePermissionsRejectsUnknownCode() {
        when(roleRepository.findById(2L)).thenReturn(Optional.of(role(2L, "OPS", false)));
        UpdateRolePermissionsRequest request = requestOf("GHOST_PERMISSION");

        ServiceException ex = catchThrowableOfType(
                () -> service().updatePermissions(2L, request), ServiceException.class);

        assertThat(ex.getErrorCode()).isEqualTo(RoleErrorCodeEnum.INVALID_PERMISSION_CODE);
    }

    @Test
    void permissionsListsTheGrantablePointsOnly() {
        PermissionEntity directory = permission("server");
        directory.setNodeType(PermissionNodeTypeEnum.DIRECTORY);
        PermissionEntity page = permission(SERVER_LIST);
        page.setNodeType(PermissionNodeTypeEnum.PAGE);
        PermissionEntity action = permission(ROLE_UPDATE);
        action.setNodeType(PermissionNodeTypeEnum.ACTION);
        when(permissionRepository.findAllByOrderBySortOrderAscIdAsc(any(org.springframework.data.domain.Pageable.class)))
                .thenReturn(List.of(directory, page, action));

        List<String> codes = service().listPermissions().getPermissionCodes();

        assertThat(codes).containsExactlyInAnyOrder(SERVER_LIST, ROLE_UPDATE);
    }

    @Test
    void listMapsRolesToViews() {
        RoleEntity r = role(5L, "OPS", false);
        r.setDescription("ops team");
        when(roleRepository.findByOrderByIdAsc(org.springframework.data.domain.PageRequest.of(0, io.mockx.service.repository.RoleRepository.MAX_ROLE_COUNT)))
                .thenReturn(Collections.singletonList(r));

        ListRoleResponse views = service().list();

        assertThat(views.getItems()).hasSize(1);
        assertThat(views.getItems().get(0).getName()).isEqualTo("OPS");
    }
}
