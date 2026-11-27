package io.mockx.security;

import io.mockx.config.AppProperties;
import io.mockx.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * OIDC（Logto）授权码流程成功回调：
 * claims.sub → JIT 建号（用户名 oidc_<sub>，默认 USER，密码不可用）→ 签发 MockX JWT →
 * 302 回前端 /oidc-callback?token=...，由前端落库并进入应用。
 * 双通道设计：本地密码登录不受影响。
 */
@Component
public class OidcLoginSuccessHandler implements AuthenticationSuccessHandler {

    private final UserService userService;
    private final JwtService jwtService;
    private final String appBaseUrl;

    public OidcLoginSuccessHandler(UserService userService,
                                   JwtService jwtService,
                                   AppProperties appProperties) {
        this.userService = userService;
        this.jwtService = jwtService;
        this.appBaseUrl = appProperties.getBaseUrl();
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request,
                                        HttpServletResponse response,
                                        Authentication authentication) throws IOException {
        if (!(authentication instanceof OAuth2AuthenticationToken)
                || !(((OAuth2AuthenticationToken) authentication).getPrincipal() instanceof OAuth2User)) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "unsupported oidc principal");
            return;
        }
        OAuth2AuthenticationToken token = (OAuth2AuthenticationToken) authentication;
        OAuth2User oidcUser = token.getPrincipal();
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

        String jwt = jwtService.generate(user.getId(), user.getUsername(), user.getRole());
        response.sendRedirect(appBaseUrl + "/oidc-callback?token="
                + URLEncoder.encode(jwt, StandardCharsets.UTF_8));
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
