package io.mockx.service;

import io.mockx.dto.role.ListRoleRow;
import io.mockx.dto.role.UpdateRolePermissionsRequest;
import io.mockx.entity.PermissionEntity;
import io.mockx.enums.PermissionNodeType;
import io.mockx.entity.RoleEntity;
import io.mockx.common.error.Asserts;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.repository.PermissionRepository;
import io.mockx.repository.RoleRepository;
import io.mockx.repository.UserRepository;
import org.apache.commons.lang3.StringUtils;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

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
    public ListRoleRow create(String name, String description, List<String> permissionCodes) {
        String trimmed = StringUtils.trimToEmpty(name);
        Asserts.isTrue(roleRepository.findByName(trimmed).isEmpty(), MockxErrorCodeEnum.ROLE_NAME_EXISTS);
        Set<String> codes = parseCodes(permissionCodes);
        RoleEntity role = new RoleEntity();
        role.setName(trimmed);
        role.setDescription(description);
        role.setSystem(false);
        role.setPermissions(new HashSet<>(permissionRepository.findByCodeIn(codes)));
        Asserts.isTrue(role.getPermissions().size() == codes.size(), MockxErrorCodeEnum.INVALID_PERMISSION_CODE);
        return toResponse(roleRepository.save(role));
    }

    @Transactional
    public ListRoleRow rename(Long id, String name, String description) {
        RoleEntity role = Asserts.notNull(roleRepository.findById(id).orElse(null), MockxErrorCodeEnum.ROLE_NOT_FOUND);
        Asserts.isTrue(!Boolean.TRUE.equals(role.getSystem()), MockxErrorCodeEnum.ROLE_SYSTEM_LOCKED);
        String trimmed = StringUtils.trimToEmpty(name);
        if (!trimmed.equals(role.getName())) {
            Asserts.isTrue(userRepository.countByRole(role.getName()) == 0, MockxErrorCodeEnum.ROLE_IN_USE);
            Asserts.isTrue(roleRepository.findByName(trimmed).isEmpty(), MockxErrorCodeEnum.ROLE_NAME_EXISTS);
        }
        role.setName(trimmed);
        if (description != null) {
            role.setDescription(description);
        }
        return toResponse(roleRepository.save(role));
    }

    @Transactional
    public void delete(Long id) {
        RoleEntity role = Asserts.notNull(roleRepository.findById(id).orElse(null), MockxErrorCodeEnum.ROLE_NOT_FOUND);
        Asserts.isTrue(!Boolean.TRUE.equals(role.getSystem()), MockxErrorCodeEnum.ROLE_SYSTEM_LOCKED);
        Asserts.isTrue(userRepository.countByRole(role.getName()) == 0, MockxErrorCodeEnum.ROLE_IN_USE);
        roleRepository.delete(role);
    }

    private Set<String> parseCodes(List<String> permissionCodes) {
        Set<String> codes = new HashSet<>();
        if (permissionCodes != null) {
            for (String code : permissionCodes) {
                Asserts.isTrue(code != null && !code.isBlank(), MockxErrorCodeEnum.INVALID_PERMISSION_CODE);
                codes.add(code.trim());
            }
        }
        return codes;
    }

    @Transactional(readOnly = true)
    public List<ListRoleRow> list() {
        return roleRepository.findByOrderByIdAsc(PageRequest.of(0, RoleRepository.MAX_ROLE_COUNT))
                .stream().map(this::toResponse).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<String> permissions() {
        return permissionRepository.findAllByOrderBySortOrderAscIdAsc(PageRequest.of(0, PermissionRepository.MAX_PERMISSION_COUNT)).stream()
                .filter(point -> point.getNodeType() != PermissionNodeType.DIRECTORY)
                .map(PermissionEntity::getCode)
                .filter(code -> code != null)
                .sorted()
                .toList();
    }

    @Transactional
    public ListRoleRow updatePermissions(Long id, UpdateRolePermissionsRequest request) {
        RoleEntity role = Asserts.notNull(roleRepository.findById(id).orElse(null), MockxErrorCodeEnum.ROLE_NOT_FOUND);
        Asserts.isTrue(!(Boolean.TRUE.equals(role.getSystem()) && "ADMIN".equals(role.getName())),
                MockxErrorCodeEnum.ROLE_PERMISSIONS_LOCKED);
        Set<String> codes = parseCodes(request.getPermissions());
        List<PermissionEntity> entities = permissionRepository.findByCodeIn(codes);
        Asserts.isTrue(entities.size() == codes.size(), MockxErrorCodeEnum.INVALID_PERMISSION_CODE);
        role.setPermissions(new HashSet<>(entities));
        return toResponse(roleRepository.save(role));
    }

    private ListRoleRow toResponse(RoleEntity role) {
        List<String> permissions = role.getPermissions().stream()
                .map(permission -> permission.getCode())
                .sorted()
                .collect(Collectors.toList());
        return new ListRoleRow(role.getId(), role.getName(), role.getDescription(), role.getSystem(), permissions);
    }
}
