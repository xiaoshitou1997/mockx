package io.mockx.service;

import io.mockx.dto.role.RoleView;
import io.mockx.dto.role.UpdateRolePermissionsRequest;
import io.mockx.entity.PermissionEntity;
import io.mockx.entity.RoleEntity;
import io.mockx.enums.Permission;
import io.mockx.exception.BizException;
import io.mockx.exception.ErrorCode;
import io.mockx.repository.PermissionRepository;
import io.mockx.repository.RoleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class RoleService {

    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;
    private final io.mockx.repository.UserRepository userRepository;

    public RoleService(RoleRepository roleRepository, PermissionRepository permissionRepository,
                       io.mockx.repository.UserRepository userRepository) {
        this.roleRepository = roleRepository;
        this.permissionRepository = permissionRepository;
        this.userRepository = userRepository;
    }

    /** 创建自定义角色：权限集从内置 Permission 枚举中选取，重名拒绝。 */
    @Transactional
    public RoleView create(String name, String description, List<String> permissionCodes) {
        String trimmed = name == null ? "" : name.trim();
        if (trimmed.isEmpty()) throw BizException.of(ErrorCode.BAD_REQUEST);
        if (roleRepository.findByName(trimmed).isPresent()) throw BizException.of(ErrorCode.BAD_REQUEST);
        Set<Permission> codes = parseCodes(permissionCodes);
        RoleEntity role = new RoleEntity();
        role.setName(trimmed);
        role.setDescription(description);
        role.setSystem(false);
        role.setPermissions(new HashSet<>(permissionRepository.findByCodeIn(codes)));
        if (role.getPermissions().size() != codes.size()) throw BizException.of(ErrorCode.BAD_REQUEST);
        return toView(roleRepository.save(role));
    }

    /** 重命名/改描述：系统内置角色（ADMIN/USER）不可重命名。 */
    @Transactional
    public RoleView rename(Long id, String name, String description) {
        RoleEntity role = roleRepository.findById(id).orElseThrow(() -> BizException.of(ErrorCode.NOT_FOUND));
        if (Boolean.TRUE.equals(role.getSystem())) throw BizException.of(ErrorCode.FORBIDDEN);
        String trimmed = name == null ? "" : name.trim();
        if (trimmed.isEmpty()) throw BizException.of(ErrorCode.BAD_REQUEST);
        if (!trimmed.equals(role.getName()) && roleRepository.findByName(trimmed).isPresent()) {
            throw BizException.of(ErrorCode.BAD_REQUEST);
        }
        role.setName(trimmed);
        if (description != null) role.setDescription(description);
        return toView(roleRepository.save(role));
    }

    /** 删除自定义角色：被用户引用时拒绝；系统内置角色不可删。 */
    @Transactional
    public void delete(Long id) {
        RoleEntity role = roleRepository.findById(id).orElseThrow(() -> BizException.of(ErrorCode.NOT_FOUND));
        if (Boolean.TRUE.equals(role.getSystem())) throw BizException.of(ErrorCode.FORBIDDEN);
        if (userRepository.countByRole(role.getName()) > 0) {
            throw BizException.of(ErrorCode.BAD_REQUEST);
        }
        roleRepository.delete(role);
    }

    private Set<Permission> parseCodes(List<String> permissionCodes) {
        Set<Permission> codes = new HashSet<>();
        if (permissionCodes != null) {
            for (String code : permissionCodes) {
                try {
                    codes.add(Permission.valueOf(code));
                } catch (IllegalArgumentException ex) {
                    throw BizException.of(ErrorCode.BAD_REQUEST);
                }
            }
        }
        return codes;
    }

    public List<RoleView> list() {
        return roleRepository.findAll().stream().map(this::toView).collect(Collectors.toList());
    }

    public List<String> permissions() {
        List<String> codes = new ArrayList<>();
        for (Permission permission : Permission.values()) {
            codes.add(permission.name());
        }
        return codes;
    }

    @Transactional
    public RoleView updatePermissions(Long id, UpdateRolePermissionsRequest request) {
        RoleEntity role = roleRepository.findById(id).orElseThrow(() -> BizException.of(ErrorCode.NOT_FOUND));
        // ADMIN 为系统内置超管角色，权限集不可变更（2026-09-15 裁决）
        if (Boolean.TRUE.equals(role.getSystem()) && "ADMIN".equals(role.getName())) {
            throw BizException.of(ErrorCode.FORBIDDEN);
        }
        Set<Permission> codes = new HashSet<>();
        for (String code : request.getPermissions()) {
            try {
                codes.add(Permission.valueOf(code));
            } catch (IllegalArgumentException ex) {
                throw BizException.of(ErrorCode.BAD_REQUEST);
            }
        }
        List<PermissionEntity> entities = permissionRepository.findByCodeIn(codes);
        if (entities.size() != codes.size()) {
            throw BizException.of(ErrorCode.BAD_REQUEST);
        }
        role.setPermissions(new HashSet<>(entities));
        return toView(roleRepository.save(role));
    }

    private RoleView toView(RoleEntity role) {
        List<String> permissions = role.getPermissions().stream()
                .map(permission -> permission.getCode().name())
                .sorted()
                .collect(Collectors.toList());
        return new RoleView(role.getId(), role.getName(), role.getDescription(), role.getSystem(), permissions);
    }
}
