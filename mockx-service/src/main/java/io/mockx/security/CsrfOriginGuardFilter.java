package io.mockx.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URI;

/**
 * CSRF 防护（Origin 同源校验）：会话 Cookie 是浏览器自动携带凭据，受其保护的写入端点须实施 CSRF 防护。
 * 对非安全方法校验 Origin 头与请求 Host 同源；无 Origin 头的请求（API 客户端/e2e 等非浏览器调用，
 * 不是 CSRF 攻击面）放行。SameSite=Lax 会话 Cookie 与该过滤器构成双层防线。
 */
@Component
public class CsrfOriginGuardFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        if (isUnsafeMethod(request.getMethod())) {
            String origin = request.getHeader("Origin");
            if (origin != null && !origin.isBlank() && !isSameOrigin(origin, request)) {
                response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                response.setContentType("application/json");
                response.setCharacterEncoding("UTF-8");
                // 过滤器层无 MessageSource 注入点：message 保持稳定英文短语，契约 code 不变，前端按 code 映射本地文案
                response.getWriter().write("{\"code\":\"COMMON_FORBIDDEN\",\"message\":\"cross-origin request rejected\",\"data\":null}");
                return;
            }
        }
        chain.doFilter(request, response);
    }

    /** POST/PUT/DELETE/PATCH 为状态变更方法，属 CSRF 防护面。 */
    private boolean isUnsafeMethod(String method) {
        return "POST".equals(method) || "PUT".equals(method)
                || "DELETE".equals(method) || "PATCH".equals(method);
    }

    /** Origin 的 authority（host:port）与请求 Host 头一致视为同源（TLS 终止在代理层时 scheme 不参与判定）。 */
    private boolean isSameOrigin(String origin, HttpServletRequest request) {
        try {
            URI originUri = URI.create(origin);
            String originAuthority = originUri.getHost() == null
                    ? null
                    : originUri.getPort() < 0
                            ? originUri.getHost()
                            : originUri.getHost() + ":" + originUri.getPort();
            String hostHeader = request.getHeader("Host");
            return originAuthority != null && originAuthority.equals(hostHeader);
        } catch (IllegalArgumentException e) {
            // 畸形 Origin 无法判定同源，按拒绝处理
            return false;
        }
    }
}
