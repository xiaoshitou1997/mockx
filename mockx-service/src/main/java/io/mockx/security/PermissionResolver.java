package io.mockx.security;

import io.mockx.entity.WorkspaceMemberEntity;
import io.mockx.enums.Permission;
import io.mockx.enums.WorkspaceMemberRole;
import io.mockx.repository.RoleRepository;
import io.mockx.repository.WorkspaceMemberRepository;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 根据全局角色 + workspace 角色计算当前用户的完整权限集合。
 * 这是后端权限判断的唯一入口，AOP 切面和登录响应都依赖它。
 */
@Component
public class PermissionResolver {

    private final RoleRepository roleRepository;
    private final WorkspaceMemberRepository memberRepository;

    public PermissionResolver(RoleRepository roleRepository, WorkspaceMemberRepository memberRepository) {
        this.roleRepository = roleRepository;
        this.memberRepository = memberRepository;
    }

    /**
     * 解析用户的全局权限（不含 workspace 角色叠加）。
     */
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

    /**
     * 解析用户的完整权限（全局 + workspace 角色叠加）。
     * workspace 角色叠加规则：
     * - OWNER: 额外获得 workspace 管理权限 + endpoint/scene 管理权限
     * - EDITOR: 额外获得 endpoint/scene 管理权限
     * - VIEWER: 无额外权限
     */
    public Set<Permission> resolveWithWorkspace(String roleName, Long workspaceId, Long userId) {
        Set<Permission> permissions = new HashSet<>(resolveGlobal(roleName));

        if (workspaceId == null || userId == null) {
            return permissions;
        }

        // 2026-09-20 裁决：admin 为纯管理角色，不叠加 workspace 成员权限
        if ("ADMIN".equals(roleName)) {
            return permissions;
        }

        WorkspaceMemberEntity member = memberRepository
                .findByWorkspaceIdAndUserId(workspaceId, userId)
                .orElse(null);

        if (member != null) {
            WorkspaceMemberRole wsRole = member.getRole();
            if (wsRole == WorkspaceMemberRole.EDITOR || wsRole == null) {
                permissions.add(Permission.ENDPOINT_MANAGE);
                permissions.add(Permission.SCENE_MANAGE);
                permissions.add(Permission.SERVER_UPDATE);
                permissions.add(Permission.SERVER_DELETE);
                permissions.add(Permission.SERVER_START_STOP);
                permissions.add(Permission.SERVER_CLONE);
                permissions.add(Permission.SERVER_EXPORT);
            }
            // OWNER 通过 workspace.userId == userId 判断，不通过 member role
            // OWNER 权限在 requireOwner 层处理（删除/转让 workspace）
        }

        return permissions;
    }
}
