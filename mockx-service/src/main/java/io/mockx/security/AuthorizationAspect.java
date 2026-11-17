package io.mockx.security;

import io.mockx.enums.Permission;
import io.mockx.exception.BizException;
import io.mockx.exception.ErrorCode;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

import java.util.Set;

@Aspect
@Component
public class AuthorizationAspect {

    private final PermissionResolver permissionResolver;

    public AuthorizationAspect(PermissionResolver permissionResolver) {
        this.permissionResolver = permissionResolver;
    }

    @Around("@annotation(requirePermission)")
    public Object checkPermission(ProceedingJoinPoint joinPoint, RequirePermission requirePermission) throws Throwable {
        Permission required = requirePermission.value();
        Set<Permission> permissions = getCurrentPermissions();

        if (!permissions.contains(required)) {
            throw BizException.of(ErrorCode.FORBIDDEN);
        }

        return joinPoint.proceed();
    }

    private Set<Permission> getCurrentPermissions() {
        UserPrincipal principal = SecurityUtils.current();
        if (principal.getPermissions() != null && !principal.getPermissions().isEmpty()) {
            return principal.getPermissions();
        }
        // Fallback: resolve from role name if permissions not pre-loaded
        return permissionResolver.resolveGlobal(principal.getRole());
    }
}
