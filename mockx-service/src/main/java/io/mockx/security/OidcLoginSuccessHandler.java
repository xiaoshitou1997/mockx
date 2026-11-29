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

import java.util.UUID;
/**
 * OIDC (Logto) authorization code flow success callback:
 * claims.sub → JIT account creation (username oidc_&lt;sub&gt;, default USER, password unusable) → issue a MockX JWT →
 * one-time login code (Redis, 60s, single use) → 302 back to the frontend at /oidc-callback?code=...;
 * the frontend calls /api/auth/oidc/exchange with the code to obtain an HttpOnly session cookie — the JWT is never
 * passed back through the URL.
 * The id_token is archived as well (TTL aligned with session lifetime) so logout can build the IdP federated logout URL.
 * Dual-channel design: local password login is unaffected.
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

        // JIT: create the account if it does not exist (default USER role); otherwise take it as-is (sub is globally unique, idempotent)
        boolean exists = userService.getByUsername(username) != null;
        if (!exists) {
            userService.register(username, UUID.randomUUID().toString(), name);
        }
        var user = userService.getByUsername(username);
        // Disabled accounts get no session: uniformly redirect to the frontend error page (aligned with the local login USER_DISABLED semantics)
        if (user == null || user.getStatus() == UserStatus.DISABLED) {
            response.sendRedirect(appBaseUrl + "/oidc-callback?error="
                    + URLEncoder.encode("disabled", StandardCharsets.UTF_8));
            return;
        }

        String jwt = jwtService.generate(user.getId(), user.getUsername(), user.getRole());
        // Archive the id_token: federated logout needs id_token_hint; TTL aligned with session lifetime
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
