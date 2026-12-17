package io.mockx.service.service.security;

import io.mockx.service.config.AppProperties;
import io.mockx.service.config.JwtProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;


@Service
public class SessionCookieService {

    public static final String COOKIE_NAME = "mockx_session";

    public static final String ADMIN_COOKIE_NAME = "mockx_admin_session";

    private final JwtProperties jwtProperties;
    private final AppProperties appProperties;

    public SessionCookieService(JwtProperties jwtProperties, AppProperties appProperties) {
        this.jwtProperties = jwtProperties;
        this.appProperties = appProperties;
    }

    public void setAdmin(HttpServletResponse response, String token) {
        writeCookie(response, ADMIN_COOKIE_NAME, token, Duration.ofMinutes(jwtProperties.getExpireMinutes()));
    }

    public void clearAdmin(HttpServletResponse response) {
        writeCookie(response, ADMIN_COOKIE_NAME, "", Duration.ZERO);
    }

    /** 从请求 cookie 中提取管理端令牌；用户端令牌不在本读取范围。 */
    public static String adminToken(HttpServletRequest request) {
        jakarta.servlet.http.Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (jakarta.servlet.http.Cookie cookie : cookies) {
            if (ADMIN_COOKIE_NAME.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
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

    private void writeCookie(HttpServletResponse response, String name, String value, Duration maxAge) {
        ResponseCookie cookie = ResponseCookie.from(name, value)
                .httpOnly(true)
                .sameSite("Lax")
                .path("/")
                .maxAge(maxAge)
                .secure(isSecureContext())
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private boolean isSecureContext() {
        String baseUrl = appProperties.getBaseUrl();
        return baseUrl != null && baseUrl.toLowerCase().startsWith("https");
    }
}
