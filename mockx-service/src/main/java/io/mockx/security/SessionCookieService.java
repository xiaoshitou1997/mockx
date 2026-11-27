package io.mockx.security;

import io.mockx.config.AppProperties;
import io.mockx.config.JwtProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;

import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;

/**
 * 浏览器会话 Cookie：HttpOnly + SameSite=Lax，浏览器不接触 token 本体（XSS 无法窃取长效凭据）。
 * API 客户端/e2e 仍走 Authorization: Bearer 双通道（见 JwtAuthenticationFilter）。
 * CSRF 姿态：SameSite=Lax 拦截跨站写请求携带 Cookie + CORS 仅显式白名单，决策记录见交付说明。
 */
@Service
public class SessionCookieService {

    public static final String COOKIE_NAME = "mockx_session";

    private final JwtProperties jwtProperties;
    private final AppProperties appProperties;

    public SessionCookieService(JwtProperties jwtProperties, AppProperties appProperties) {
        this.jwtProperties = jwtProperties;
        this.appProperties = appProperties;
    }

    public void set(HttpServletResponse response, String token) {
        ResponseCookie cookie = ResponseCookie.from(COOKIE_NAME, token)
                .httpOnly(true)
                .sameSite("Lax")
                .path("/")
                .maxAge(Duration.ofMinutes(jwtProperties.getExpireMinutes()))
                .secure(isSecureContext())
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    public void clear(HttpServletResponse response) {
        ResponseCookie cookie = ResponseCookie.from(COOKIE_NAME, "")
                .httpOnly(true)
                .sameSite("Lax")
                .path("/")
                .maxAge(Duration.ZERO)
                .secure(isSecureContext())
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    /** 以应用基址是否 https 决定 Secure（本地 http 联调可用，生产 https 自动开启）。 */
    private boolean isSecureContext() {
        String baseUrl = appProperties.getBaseUrl();
        return baseUrl != null && baseUrl.toLowerCase().startsWith("https");
    }
}
