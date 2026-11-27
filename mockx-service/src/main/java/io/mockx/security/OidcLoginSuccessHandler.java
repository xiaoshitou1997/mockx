package io.mockx.security;

import io.mockx.config.AppProperties;
import io.mockx.config.JwtProperties;
import io.mockx.enums.UserStatus;
import io.mockx.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

/**
 * OIDC（Logto）授权码流程成功回调：
 * claims.sub → JIT 建号（用户名 oidc_&lt;sub&gt;，默认 USER，密码不可用）→ 签发 MockX JWT →
 * 一次性登录码（Redis 60s 单次有效）→ 302 回前端 /oidc-callback?code=...，
 * 前端持码调 /api/auth/oidc/exchange 换取 HttpOnly 会话 Cookie——JWT 不经 URL 回传。
 * id_token 同步存档（TTL 对齐会话有效期）供登出时构造 IdP 联邦登出地址。
 * 双通道设计：本地密码登录不受影响。
 */
@Component
public class OidcLoginSuccessHandler implements AuthenticationSuccessHandler {

    private final UserService userService;
    private final JwtService jwtService;
    private final JwtProperties jwtProperties;
    private final OidcSessionService oidcSessionService;
    private final String appBaseUrl;

    public OidcLoginSuccessHandler(UserService userService,
                                   JwtService jwtService,
                                   JwtProperties jwtProperties,
                                   OidcSessionService oidcSessionService,
                                   AppProperties appProperties) {
        this.userService = userService;
        this.jwtService = jwtService;
        this.jwtProperties = jwtProperties;
        this.oidcSessionService = oidcSessionService;
        this.appBaseUrl = appProperties.getBaseUrl();
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request,
                                        HttpServletResponse response,
                                        Authentication authentication) throws IOException {
        if (!(authentication instanceof OAuth2AuthenticationToken)
                || !(((OAuth2AuthenticationToken) authentication).getPrincipal() instanceof OidcUser)) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "unsupported oidc principal");
            return;
        }
        OAuth2AuthenticationToken token = (OAuth2AuthenticationToken) authentication;
        OidcUser oidcUser = (OidcUser) token.getPrincipal();
        Map<String, Object> claims = oidcUser.getAttributes();
        String sub = String.valueOf(claims.getOrDefault("sub", ""));
        if (sub.trim().isEmpty()) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "oidc subject missing");
            return;
        }
        String username = "oidc_" + sub;
        String name = firstNonBlank(claims.get("name"), claims.get("username"), claims.get("email"), username);

        // JIT：不存在则建号（默认 USER 角色）；存在则直接取用（sub 全局唯一，幂等）
        boolean exists = userService.getByUsername(username) != null;
        if (!exists) {
            userService.register(username, java.util.UUID.randomUUID().toString(), name);
        }
        var user = userService.getByUsername(username);
        // 禁用账号不签发会话：统一回前端错误页（与本地登录 USER_DISABLED 语义对齐）
        if (user == null || user.getStatus() == UserStatus.DISABLED) {
            response.sendRedirect(appBaseUrl + "/oidc-callback?error="
                    + URLEncoder.encode("disabled", StandardCharsets.UTF_8));
            return;
        }

        String jwt = jwtService.generate(user.getId(), user.getUsername(), user.getRole());
        // id_token 存档：联邦登出需要 id_token_hint，TTL 对齐会话有效期
        if (oidcUser.getIdToken() != null) {
            oidcSessionService.storeIdToken(user.getId(), oidcUser.getIdToken().getTokenValue(),
                    Duration.ofMinutes(jwtProperties.getExpireMinutes()));
        }
        String code = oidcSessionService.issueLoginCode(jwt);
        response.sendRedirect(appBaseUrl + "/oidc-callback?code="
                + URLEncoder.encode(code, StandardCharsets.UTF_8));
    }

    private String firstNonBlank(Object... values) {
        for (Object v : values) {
            if (v instanceof String) {
                String s = (String) v;
                if (!s.trim().isEmpty()) return s;
            }
        }
        return "OIDC User";
    }
}
