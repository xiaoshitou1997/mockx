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

/**
 * 统一认证过滤器（R1' 合表改向）：单一令牌体系，claims.role ∈ USER/SUPER/OPS/AUDITOR，
 * authorities = ROLE_<role>；平台管理面（/admin-api/**）由 SecurityFilterChain 的
 * hasAnyAuthority(ROLE_SUPER/OPS/AUDITOR) 守卫，用户面登录即全功能（业务约束在 Service 层：
 * 工作区归属 + 配额）。管理员=特权用户（sub2api/GitLab 同款形态）。
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);

    public static final String SESSION_EXPIRED_ATTRIBUTE = "MOCKX_SESSION_EXPIRED";

    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final TokenBlacklistService tokenBlacklistService;

    public JwtAuthenticationFilter(JwtService jwtService, UserRepository userRepository,
                                   TokenBlacklistService tokenBlacklistService) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
        this.tokenBlacklistService = tokenBlacklistService;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        // 链内无条件清上下文：JSESSIONID 是全 ServletContext 共享的 Tomcat 会话，
        // SecurityContextHolderFilter 会从共享 session 恢复旧上下文——认证上下文只能来自本 filter。
        SecurityContextHolder.clearContext();

        String token = resolveToken(request);
        if (token != null) {
            try {
                Claims claims = jwtService.parse(token);
                if (tokenBlacklistService.isRevoked(claims, token)) {
                    chain.doFilter(request, response);
                    return;
                }
                Long userId = Long.valueOf(claims.getSubject());
                UserEntity user = userRepository.findById(userId).orElse(null);
                if (user == null || user.getStatus() == UserStatusEnum.DISABLED) {
                    chain.doFilter(request, response);
                    return;
                }
                String username = claims.get("username", String.class);
                String roleName = user.getRole();
                UserPrincipal principal = new UserPrincipal(userId, username, roleName);
                List<SimpleGrantedAuthority> authorities =
                        List.of(new SimpleGrantedAuthority("ROLE_" + roleName));
                UsernamePasswordAuthenticationToken authentication =
                        new UsernamePasswordAuthenticationToken(principal, null, authorities);
                authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } catch (ExpiredJwtException e) {
                log.debug("Session credential expired");
                request.setAttribute(SESSION_EXPIRED_ATTRIBUTE, Boolean.TRUE);
            } catch (Exception e) {
                log.debug("Ignoring invalid credential: {}", e.getMessage());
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
