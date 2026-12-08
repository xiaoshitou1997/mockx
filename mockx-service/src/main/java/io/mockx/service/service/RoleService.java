package io.mockx.service.service;

import io.mockx.service.response.role.UpdateRolePermissionsResponse;
import io.mockx.service.response.role.RenameRoleResponse;
import io.mockx.service.response.role.ListRoleResponse;
import io.mockx.service.response.role.ListRolePermissionsResponse;
import io.mockx.service.response.role.CreateRoleResponse;
import io.mockx.service.response.role.ListRoleResponseItem;
import io.mockx.service.request.role.UpdateRolePermissionsRequest;
import io.mockx.service.entity.PermissionEntity;
import io.mockx.service.enums.PermissionNodeTypeEnum;
import io.mockx.service.entity.RoleEntity;
import io.mockx.common.error.Asserts;
import io.mockx.service.repository.PermissionRepository;
import io.mockx.service.repository.RoleRepository;
import io.mockx.service.repository.UserRepository;
import org.apache.commons.lang3.StringUtils;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import io.mockx.service.exception.RoleErrorCodeEnum;


@Service
public class RoleService {

    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;
    private final UserRepository userRepository;

    public RoleService(RoleRepository roleRepository, PermissionRepository permissionRepository,
                       UserRepository userRepository) {
        this.roleRepository = roleRepository;
        this.permissionRepository = permissionRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public CreateRoleResponse create(String name, String description, List<String> permissionCodes) {
        String trimmed = StringUtils.trimToEmpty(name);
        Asserts.isTrue(roleRepository.findByName(trimmed).isEmpty(), RoleErrorCodeEnum.ROLE_NAME_EXISTS);
        Set<String> codes = parseCodes(permissionCodes);
        RoleEntity role = new RoleEntity();
        role.setName(trimmed);
        role.setDescription(description);
        role.setSystem(false);
        role.setPermissions(new HashSet<>(permissionRepository.findByCodeIn(codes)));
        Asserts.isTrue(role.getPermissions().size() == codes.size(), RoleErrorCodeEnum.INVALID_PERMISSION_CODE);
        RoleEntity savedRole = roleRepository.save(role);
        List<String> resolvedCodes = savedRole.getPermissions().stream().map(PermissionEntity::getCode).sorted().collect(Collectors.toList());
        return new CreateRoleResponse(savedRole.getId(), savedRole.getName(), savedRole.getDescription(), savedRole.getSystem(), resolvedCodes);
    }

    @Transactional
    public RenameRoleResponse rename(Long id, String name, String description) {
        RoleEntity role = Asserts.notNull(roleRepository.findById(id).orElse(null), RoleErrorCodeEnum.ROLE_NOT_FOUND);
        Asserts.isTrue(!Boolean.TRUE.equals(role.getSystem()), RoleErrorCodeEnum.ROLE_SYSTEM_LOCKED);
        String trimmed = StringUtils.trimToEmpty(name);
        if (!trimmed.equals(role.getName())) {
            Asserts.isTrue(userRepository.countByRole(role.getName()) == 0, RoleErrorCodeEnum.ROLE_IN_USE);
            Asserts.isTrue(roleRepository.findByName(trimmed).isEmpty(), RoleErrorCodeEnum.ROLE_NAME_EXISTS);
        }
        role.setName(trimmed);
        if (description != null) {
            role.setDescription(description);
        }
        RoleEntity savedRole = roleRepository.save(role);
        List<String> permissionCodes = savedRole.getPermissions().stream().map(PermissionEntity::getCode).sorted().collect(Collectors.toList());
        return new RenameRoleResponse(savedRole.getId(), savedRole.getName(), savedRole.getDescription(), savedRole.getSystem(), permissionCodes);
    }

    @Transactional
    public void delete(Long id) {
        RoleEntity role = Asserts.notNull(roleRepository.findById(id).orElse(null), RoleErrorCodeEnum.ROLE_NOT_FOUND);
        Asserts.isTrue(!Boolean.TRUE.equals(role.getSystem()), RoleErrorCodeEnum.ROLE_SYSTEM_LOCKED);
        Asserts.isTrue(userRepository.countByRole(role.getName()) == 0, RoleErrorCodeEnum.ROLE_IN_USE);
        roleRepository.delete(role);
    }

    private Set<String> parseCodes(List<String> permissionCodes) {
        Set<String> codes = new HashSet<>();
        if (permissionCodes != null) {
            for (String code : permissionCodes) {
                Asserts.isTrue(code != null && !code.isBlank(), RoleErrorCodeEnum.INVALID_PERMISSION_CODE);
                codes.add(code.trim());
            }
        }
        return codes;
    }

    @Transactional(readOnly = true)
    public ListRoleResponse list() {
        return new ListRoleResponse(roleRepository.findByOrderByIdAsc(PageRequest.of(0, RoleRepository.MAX_ROLE_COUNT))
                .stream().map(this::toResponse).collect(Collectors.toList()));
    }

    @Transactional(readOnly = true)
    public ListRolePermissionsResponse listPermissions() {
        return new ListRolePermissionsResponse(permissionRepository.findAllByOrderBySortOrderAscIdAsc(PageRequest.of(0, PermissionRepository.MAX_PERMISSION_COUNT)).stream()
                .filter(point -> point.getNodeType() != PermissionNodeTypeEnum.DIRECTORY)
                .map(PermissionEntity::getCode)
                .filter(code -> code != null)
                .sorted()
                .toList());
    }

    @Transactional
    public UpdateRolePermissionsResponse updatePermissions(Long id, UpdateRolePermissionsRequest request) {
        RoleEntity role = Asserts.notNull(roleRepository.findById(id).orElse(null), RoleErrorCodeEnum.ROLE_NOT_FOUND);
        Asserts.isTrue(!(Boolean.TRUE.equals(role.getSystem()) && "ADMIN".equals(role.getName())),
                RoleErrorCodeEnum.ROLE_PERMISSIONS_LOCKED);
        Set<String> codes = parseCodes(request.getPermissions());
        List<PermissionEntity> entities = permissionRepository.findByCodeIn(codes);
        Asserts.isTrue(entities.size() == codes.size(), RoleErrorCodeEnum.INVALID_PERMISSION_CODE);
        role.setPermissions(new HashSet<>(entities));
        RoleEntity savedRole = roleRepository.save(role);
        List<String> permissionCodes = savedRole.getPermissions().stream().map(PermissionEntity::getCode).sorted().collect(Collectors.toList());
        return new UpdateRolePermissionsResponse(savedRole.getId(), savedRole.getName(), savedRole.getDescription(), savedRole.getSystem(), permissionCodes);
    }

    private ListRoleResponseItem toResponse(RoleEntity role) {
        List<String> permissions = role.getPermissions().stream()
                .map(permission -> permission.getCode())
                .sorted()
                .collect(Collectors.toList());
        return new ListRoleResponseItem(role.getId(), role.getName(), role.getDescription(), role.getSystem(), permissions);
    }
}
