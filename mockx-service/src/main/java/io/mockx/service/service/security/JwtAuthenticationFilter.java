package io.mockx.service.service.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.mockx.service.entity.UserEntity;
import io.mockx.service.entity.enums.UserStatusEnum;
import io.mockx.service.repository.UserRepository;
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
import java.util.List;

import io.mockx.service.service.security.JwtService;
import io.mockx.service.service.security.PermissionResolver;
import io.mockx.service.service.security.SessionCookieService;
import io.mockx.service.service.security.TokenBlacklistService;
import io.mockx.service.service.security.UserPrincipal;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);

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
                if ("ADMIN".equals(claims.get("principalType", String.class))) {
                    // 拒收但不 clearContext：扁平注册实例晚于管理链运行，清掉会破坏管理端
                    // 已设置的上下文（AdminUserController 401 事故 2026-12-18）。跳过即拒收。
                    chain.doFilter(request, response);
                    return;
                }
                Long userId = Long.valueOf(claims.getSubject());
                UserEntity user = userRepository.findById(userId).orElse(null);
                if (user == null || user.getStatus() == UserStatusEnum.DISABLED) {
                    SecurityContextHolder.clearContext();
                    chain.doFilter(request, response);
                    return;
                }
                String username = claims.get("username", String.class);
                String roleName = claims.get("role", String.class);
                UserPrincipal principal = new UserPrincipal(userId, username, roleName);
                principal.setPermissions(permissionResolver.resolveGlobal(roleName));
                List<SimpleGrantedAuthority> authorities = permissionResolver.authoritiesFor(roleName);
                UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(principal, null, authorities);
                authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } catch (ExpiredJwtException e) {
                log.debug("Session credential expired");
                SecurityContextHolder.clearContext();
                request.setAttribute(SESSION_EXPIRED_ATTRIBUTE, Boolean.TRUE);
            } catch (Exception e) {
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
