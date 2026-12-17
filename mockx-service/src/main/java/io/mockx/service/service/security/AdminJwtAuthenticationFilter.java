package io.mockx.service.service.security;

import io.mockx.service.entity.AdminAccountEntity;
import io.mockx.service.entity.enums.UserStatusEnum;
import io.mockx.service.repository.AdminAccountRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;


/**
 * 管理端会话过滤器：只认 administrators 表账号的 ADMIN 类型令牌与 mockx_admin_session cookie。
 * 用户端令牌（principalType=USER）在本过滤器下一律不认证，两套会话互不互通。
 */
@Component
public class AdminJwtAuthenticationFilter extends OncePerRequestFilter {

    public static final String SESSION_EXPIRED_ATTRIBUTE = "MOCKX_ADMIN_SESSION_EXPIRED";

    private final JwtService jwtService;
    private final AdminAccountRepository adminAccountRepository;
    private final TokenBlacklistService tokenBlacklistService;

    public AdminJwtAuthenticationFilter(JwtService jwtService,
                                        AdminAccountRepository adminAccountRepository,
                                        TokenBlacklistService tokenBlacklistService) {
        this.jwtService = jwtService;
        this.adminAccountRepository = adminAccountRepository;
        this.tokenBlacklistService = tokenBlacklistService;
    }

    /**
     * 绕过 OncePerRequestFilter 的请求级去重：本过滤器会同时存在于安全链内与
     * MockMvc/容器的外层注册，链边界会清空上下文——每次执行都重新认证（幂等），
     * 保证到达控制器的 SecurityContext 一定有效。
     */
    @Override
    public void doFilter(jakarta.servlet.ServletRequest request, jakarta.servlet.ServletResponse response,
                         jakarta.servlet.FilterChain chain) throws ServletException, IOException {
        doFilterInternal((HttpServletRequest) request, (HttpServletResponse) response, chain);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String token = resolveToken(request);

        // 不判已有上下文：MockMvc/容器可能存在链外注册实例先设过上下文又被链边界清空的情形，
        // 链内实例一律重新认证（幂等），保证到达控制器的上下文一定有效。
        if (token != null) {
            try {
                var claims = jwtService.parse(token);
                if (!tokenBlacklistService.isRevoked(claims, token)
                        && "ADMIN".equals(claims.get("principalType", String.class))) {
                    Long adminId = Long.valueOf(claims.getSubject());
                    String roleName = claims.get("role", String.class);
                    AdminAccountEntity admin = adminAccountRepository.findById(adminId).orElse(null);
                    if (admin == null || admin.getStatus() != UserStatusEnum.ENABLED
                            || !admin.getRole().name().equals(roleName)) {
                        request.setAttribute(SESSION_EXPIRED_ATTRIBUTE, Boolean.TRUE);
                    } else {
                        UserPrincipal principal = new UserPrincipal(admin.getId(), admin.getUsername(),
                                admin.getRole().name());
                        List<SimpleGrantedAuthority> authorities =
                                List.of(new SimpleGrantedAuthority("ROLE_" + admin.getRole().name()));
                        UsernamePasswordAuthenticationToken authentication =
                                new UsernamePasswordAuthenticationToken(principal, null, authorities);
                        SecurityContextHolder.getContext().setAuthentication(authentication);
                    }
                }
            } catch (Exception e) {

                request.setAttribute(SESSION_EXPIRED_ATTRIBUTE, Boolean.TRUE);
            }
        }
        chain.doFilter(request, response);
    }

    private String resolveToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            return header.substring(7);
        }
        jakarta.servlet.http.Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (jakarta.servlet.http.Cookie cookie : cookies) {
            if (SessionCookieService.ADMIN_COOKIE_NAME.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }
}
