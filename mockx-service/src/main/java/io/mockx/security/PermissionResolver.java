package io.mockx.security;

import io.mockx.enums.Permission;
import io.mockx.repository.RoleRepository;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 解析用户的全局功能权限集（角色 → 权限点）。
 *
 * <p>授权链分工：入口层由 {@link AuthorizationAspect} 按本类解析的功能权限点校验；
 * workspace 成员角色（EDITOR/VIEWER/OWNER）属于数据范围授权，由
 * {@code WorkspaceService.requireRead/requireWrite/requireOwner} 在 Service 业务边界校验，
 * 两者不互相替代（java-guide「角色与权限」）。</p>
 */
@Component
public class PermissionResolver {

    private final RoleRepository roleRepository;

    public PermissionResolver(RoleRepository roleRepository) {
        this.roleRepository = roleRepository;
    }

    /** 解析用户的全局权限（角色 → 权限点集合）；角色缺失返回空集，不降级为放行。 */
    public Set<Permission> resolveGlobal(String roleName) {
        if (roleName == null) {
            return Collections.emptySet();
        }
        return roleRepository.findByName(roleName)
                .map(role -> role.getPermissions().stream()
                        .map(permission -> permission.getCode())
                        .collect(Collectors.toSet()))
                .orElse(Collections.emptySet());
    }
}
