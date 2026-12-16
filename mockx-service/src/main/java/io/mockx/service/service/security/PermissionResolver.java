package io.mockx.service.service.security;

import io.mockx.service.repository.RoleRepository;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;


@Component
public class PermissionResolver {

    private final RoleRepository roleRepository;

    public PermissionResolver(RoleRepository roleRepository) {
        this.roleRepository = roleRepository;
    }

    public List<SimpleGrantedAuthority> authoritiesFor(String roleName) {
        List<SimpleGrantedAuthority> authorities = new ArrayList<>();
        if (roleName != null) {
            authorities.add(new SimpleGrantedAuthority("ROLE_" + roleName));
        }
        for (String permission : resolveGlobal(roleName)) {
            authorities.add(new SimpleGrantedAuthority(permission));
        }
        return authorities;
    }

    public Set<String> resolveGlobal(String roleName) {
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
