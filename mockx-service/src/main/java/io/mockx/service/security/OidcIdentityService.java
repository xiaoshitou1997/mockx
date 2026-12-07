package io.mockx.service.security;

import io.mockx.service.entity.UserEntity;
import io.mockx.service.enums.UserStatusEnum;
import io.mockx.service.repository.RoleRepository;
import io.mockx.service.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import io.mockx.service.security.PermissionResolver;

@Component
public class OidcIdentityService implements OAuth2UserService<OidcUserRequest, OidcUser> {

    private static final Logger log = LoggerFactory.getLogger(OidcIdentityService.class);

    private static final List<String> ROLE_CLAIMS = List.of("roles", "groups", "role");

    private static final List<String> USERNAME_CLAIMS = List.of("preferred_username", "username", "email");

    private static final List<String> NAME_CLAIMS = List.of("name", "username", "email");

    private final OAuth2UserService<OidcUserRequest, OidcUser> delegate;
    private final UserService userService;
    private final RoleRepository roleRepository;
    private final PermissionResolver permissionResolver;

    public OidcIdentityService(ObjectProvider<OidcUserService> delegateProvider, UserService userService,
                               RoleRepository roleRepository, PermissionResolver permissionResolver) {
        this.delegate = delegateProvider.getIfAvailable(OidcUserService::new);
        this.userService = userService;
        this.roleRepository = roleRepository;
        this.permissionResolver = permissionResolver;
    }

    @Override
    public OidcUser loadUser(OidcUserRequest userRequest) {
        OidcUser oidcUser = delegate.loadUser(userRequest);
        Map<String, Object> claims = oidcUser.getAttributes();
        String subject = String.valueOf(claims.getOrDefault("sub", ""));
        if (subject.isBlank()) {
            return oidcUser;
        }
        String username = "oidc_" + subject;
        String name = firstNonBlank(claims, NAME_CLAIMS);
        String roleName = resolveRole(claims);

        UserEntity user = userService.findByUsername(username);
        if (user == null) {
            user = userService.registerOidcUser(username, name, roleName);
            log.info("OIDC account provisioned: username={} role={}", username, user.getRole());
        }
        if (user.getStatus() == UserStatusEnum.DISABLED) {
            log.warn("OIDC login rejected for a disabled account: username={}", username);
        }

        Collection<SimpleGrantedAuthority> authorities = new ArrayList<>();
        authorities.add(new SimpleGrantedAuthority("ROLE_" + user.getRole()));
        for (String permission : permissionResolver.resolveGlobal(user.getRole())) {
            authorities.add(new SimpleGrantedAuthority(permission));
        }
        return new DefaultOidcUser(authorities, oidcUser.getIdToken(), oidcUser.getUserInfo());
    }

    private String resolveRole(Map<String, Object> claims) {
        for (String claim : ROLE_CLAIMS) {
            Object raw = claims.get(claim);
            if (raw == null) {
                continue;
            }
            Collection<String> candidates = raw instanceof Collection<?> collection
                    ? collection.stream().map(String::valueOf).toList()
                    : List.of(String.valueOf(raw));
            for (String candidate : candidates) {
                String roleName = candidate.trim();
                if (roleName.isEmpty() || "ADMIN".equalsIgnoreCase(roleName)) {
                    continue;
                }
                if (roleRepository.findByName(roleName).isPresent()) {
                    return roleName;
                }
            }
        }
        return null;
    }

    private String firstNonBlank(Map<String, Object> claims, List<String> claimNames) {
        for (String claim : claimNames) {
            Object value = claims.get(claim);
            if (value instanceof String text && !text.isBlank()) {
                return text;
            }
        }
        return null;
    }
}
