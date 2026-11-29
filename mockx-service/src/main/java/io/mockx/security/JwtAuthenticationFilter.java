package io.mockx.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.mockx.entity.UserEntity;
import io.mockx.enums.UserStatus;
import io.mockx.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Collections;
import java.util.List;

/**
 * JWT dual-channel authentication: browsers use the HttpOnly session cookie (SessionCookieService), while API
 * clients/e2e use Authorization: Bearer. The two are equivalent and share the same blacklist check.
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);

    /** Expired-credential marker: the entry point maps it to COMMON_SESSION_EXPIRED (other unauthenticated cases map to COMMON_UNAUTHORIZED). */
    public static final String SESSION_EXPIRED_ATTRIBUTE = "MOCKX_SESSION_EXPIRED";

    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final PermissionResolver permissionResolver;
    private final TokenBlacklistService tokenBlacklistService;

    public JwtAuthenticationFilter(JwtService jwtService, UserRepository userRepository,
                                   PermissionResolver permissionResolver,
                                   TokenBlacklistService tokenBlacklistService) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
        this.permissionResolver = permissionResolver;
        this.tokenBlacklistService = tokenBlacklistService;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        String token = resolveToken(request);
        if (token != null) {
            try {
                Claims claims = jwtService.parse(token);
                if (tokenBlacklistService.isRevoked(claims, token)) {
                    SecurityContextHolder.clearContext();
                    chain.doFilter(request, response);
                    return;
                }
                Long userId = Long.valueOf(claims.getSubject());
                UserEntity user = userRepository.findById(userId).orElse(null);
                if (user == null || user.getStatus() == UserStatus.DISABLED) {
                    SecurityContextHolder.clearContext();
                    chain.doFilter(request, response);
                    return;
                }
                String username = claims.get("username", String.class);
                String roleName = claims.get("role", String.class);
                UserPrincipal principal = new UserPrincipal(userId, username, roleName);
                principal.setPermissions(permissionResolver.resolveGlobal(roleName));
                List<SimpleGrantedAuthority> authorities = Collections.singletonList(new SimpleGrantedAuthority("ROLE_" + roleName));
                UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(principal, null, authorities);
                authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } catch (ExpiredJwtException e) {
                // Expired credentials pass through as unauthenticated but are marked SESSION_EXPIRED: the entry point maps them to COMMON_SESSION_EXPIRED
                log.debug("Session credential expired");
                SecurityContextHolder.clearContext();
                request.setAttribute(SESSION_EXPIRED_ATTRIBUTE, Boolean.TRUE);
            } catch (Exception e) {
                // Invalid credentials pass through as unauthenticated (the entry point uniformly returns COMMON_UNAUTHORIZED); log only the reason, never the credential value
                log.debug("Ignoring invalid credential: {}", e.getMessage());
                SecurityContextHolder.clearContext();
            }
        }
        chain.doFilter(request, response);
    }

    private String resolveToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            return header.substring(7);
        }
        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            for (Cookie cookie : cookies) {
                if (SessionCookieService.COOKIE_NAME.equals(cookie.getName())) {
                    return cookie.getValue();
                }
            }
        }
        return null;
    }
}
