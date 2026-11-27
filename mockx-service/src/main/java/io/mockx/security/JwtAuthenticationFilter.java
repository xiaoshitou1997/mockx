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
 * JWT 双通道认证：浏览器走 HttpOnly 会话 Cookie（SessionCookieService），API 客户端/e2e
 * 走 Authorization: Bearer。两者等效，同一黑名单校验。
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);

    /** 凭据过期标记：入口点据此映射 COMMON_SESSION_EXPIRED（其余未认证为 COMMON_UNAUTHORIZED）。 */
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
                // 过期凭据按未认证放行，但标记 SESSION_EXPIRED：入口点区分映射 COMMON_SESSION_EXPIRED
                log.debug("会话凭据已过期");
                SecurityContextHolder.clearContext();
                request.setAttribute(SESSION_EXPIRED_ATTRIBUTE, Boolean.TRUE);
            } catch (Exception e) {
                // 无效凭据按未认证放行（由入口点统一返回 COMMON_UNAUTHORIZED）；仅记原因不记凭据值
                log.debug("忽略非法凭据：{}", e.getMessage());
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
