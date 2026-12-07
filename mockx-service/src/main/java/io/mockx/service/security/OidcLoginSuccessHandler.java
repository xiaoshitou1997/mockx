package io.mockx.service.security;

import io.mockx.service.config.AppProperties;
import io.mockx.service.config.JwtProperties;
import io.mockx.service.enums.UserStatusEnum;
import io.mockx.service.service.UserService;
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
import io.mockx.service.security.JwtService;

import io.mockx.service.security.OidcSessionService;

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
        var user = userService.findByUsername(username);
        if (user == null || user.getStatus() == UserStatusEnum.DISABLED) {
            response.sendRedirect(appBaseUrl + "/oidc-callback?error="
                    + URLEncoder.encode("disabled", StandardCharsets.UTF_8));
            return;
        }

        String jwt = jwtService.generate(user.getId(), user.getUsername(), user.getRole());
        if (oidcUser.getIdToken() != null) {
            oidcSessionService.storeIdToken(user.getId(), oidcUser.getIdToken().getTokenValue(),
                    Duration.ofMinutes(jwtProperties.getExpireMinutes()));
        }
        String code = oidcSessionService.issueLoginCode(jwt);
        response.sendRedirect(appBaseUrl + "/oidc-callback?code="
                + URLEncoder.encode(code, StandardCharsets.UTF_8));
    }
}
