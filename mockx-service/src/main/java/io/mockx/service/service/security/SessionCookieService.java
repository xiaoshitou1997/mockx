package io.mockx.service.service.security;

import io.mockx.service.config.AppProperties;
import io.mockx.service.config.JwtProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;

import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;


/**
 * 用户端会话 Cookie（R1' 合表改向）：单一令牌体系只有 mockx_session 一个 Cookie；
 * 管理端独立 Cookie（mockx_admin_session）随管理员合表退役。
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

    /**
     * Secure 标志走独立配置（2026-12-21 推广裁决）：不再从 base-url 推断——base-url 缺省占位值曾致 HTTP 部署
     * 误发 Secure Cookie，Chromium 拒收使非 localhost 访问登录态失效。缺省 false（HTTP 直连可用）；HTTPS 部署显式置 true。
     */
    private boolean isSecureContext() {
        return appProperties.isSessionCookieSecure();
    }
}
