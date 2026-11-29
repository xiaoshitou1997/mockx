package io.mockx.config;

import io.mockx.entity.RoleEntity;
import io.mockx.entity.PermissionEntity;
import io.mockx.enums.Permission;
import io.mockx.repository.PermissionRepository;
import io.mockx.repository.RoleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.boot.ApplicationArguments;
@Component
public class RoleSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(RoleSeeder.class);
    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;

    public RoleSeeder(RoleRepository roleRepository, PermissionRepository permissionRepository) {
        this.roleRepository = roleRepository;
        this.permissionRepository = permissionRepository;
    }

    @Override
    public void run(ApplicationArguments args) {
        seedPermissions();
        // ADMIN is a pure administration role (ruling of 2026-09-20, superseding the 2026-09 ruling of "also a regular user"):
        // it keeps only operations management plus read-only browsing of platform-wide business config, with no business write
        // permissions at all; business operations should use a regular user account.
        seedIfAbsent("ADMIN", "System administrator (operations management, business config read-only)", true, new HashSet<>(Arrays.asList(
                Permission.USER_VIEW, Permission.USER_CREATE, Permission.USER_UPDATE,
                Permission.USER_DISABLE, Permission.USER_RESET_PASSWORD,
                Permission.ROLE_VIEW, Permission.ROLE_UPDATE,
                Permission.DASHBOARD_ADMIN, Permission.SERVER_VIEW_ALL,
                Permission.SERVER_LIST, Permission.SERVER_VIEW,
                Permission.TEMPLATE_VIEW,
                Permission.REQUEST_LOG_VIEW, Permission.AUDIT_VIEW,
                Permission.DIAMETER_DICT_MANAGE, Permission.SCRIPT_VIEW
        )));

        seedIfAbsent("USER", "Regular user (manages own servers/endpoints/scenes)", true, new HashSet<>(Arrays.asList(
                Permission.SERVER_LIST, Permission.SERVER_VIEW,
                Permission.SERVER_CREATE, Permission.SERVER_UPDATE, Permission.SERVER_DELETE,
                Permission.SERVER_START_STOP, Permission.SERVER_CLONE,
                Permission.SERVER_EXPORT, Permission.SERVER_IMPORT,
                Permission.ENDPOINT_MANAGE, Permission.SCENE_MANAGE,
                Permission.WORKSPACE_CREATE, Permission.WORKSPACE_RENAME,
                Permission.WORKSPACE_TRANSFER, Permission.WORKSPACE_DELETE,
                Permission.WORKSPACE_MANAGE_MEMBERS,
                Permission.CONVERSATION_CREATE, Permission.CONVERSATION_VIEW,
                Permission.TEMPLATE_VIEW, Permission.TEMPLATE_INSTANTIATE, Permission.TEMPLATE_IMPORT,
                Permission.TEMPLATE_DELETE,
                Permission.REQUEST_LOG_VIEW, Permission.AUDIT_VIEW,
                Permission.API_KEY_MANAGE, Permission.SCRIPT_VIEW, Permission.LLM_VIEW,
                Permission.DIAMETER_DICT_MANAGE
        )));
    }

    private void seedIfAbsent(String name, String description, boolean isSystem, Set<Permission> permissions) {
        if (!roleRepository.existsByName(name)) {
            RoleEntity role = RoleEntity.of(name, description, isSystem);
            role.setPermissions(new HashSet<>(permissionRepository.findByCodeIn(permissions)));
            roleRepository.save(role);
            log.info("Role seeded: {} ({} permissions)", name, permissions.size());
        }
    }

    private void seedPermissions() {
        Set<Permission> existingCodes = permissionRepository.findAll().stream()
                .map(PermissionEntity::getCode)
                .collect(Collectors.toSet());
        List<PermissionEntity> missingPermissions = new ArrayList<>();
        for (Permission permission : Permission.values()) {
            if (!existingCodes.contains(permission)) {
                PermissionEntity entity = new PermissionEntity();
                entity.setCode(permission);
                missingPermissions.add(entity);
            }
        }
        if (!missingPermissions.isEmpty()) {
            permissionRepository.saveAll(missingPermissions);
        }
    }
}
