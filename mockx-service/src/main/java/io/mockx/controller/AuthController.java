package io.mockx.controller;

import io.mockx.common.error.CommonErrorCodeEnum;

import io.mockx.common.web.ApiResponse;
import io.mockx.config.AppProperties;
import io.mockx.dto.auth.LoginRequest;
import io.mockx.dto.auth.LoginResponse;
import io.mockx.dto.auth.LogoutResponse;
import io.mockx.dto.auth.OidcExchangeRequest;
import io.mockx.dto.user.UserView;
import io.mockx.entity.UserEntity;
import io.mockx.common.error.ServiceException;
import io.mockx.security.JwtService;
import io.mockx.security.OidcSessionService;
import io.mockx.security.PermissionResolver;
import io.mockx.security.SecurityUtils;
import io.mockx.security.SessionCookieService;
import io.mockx.security.TokenBlacklistService;
import io.mockx.service.AuthService;
import io.mockx.service.UserService;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final UserService userService;
    private final PermissionResolver permissionResolver;
    private final JwtService jwtService;
    private final TokenBlacklistService tokenBlacklistService;
    private final SessionCookieService sessionCookieService;
    private final OidcSessionService oidcSessionService;
    private final AppProperties appProperties;

    public AuthController(AuthService authService, UserService userService, PermissionResolver permissionResolver,
                          JwtService jwtService, TokenBlacklistService tokenBlacklistService,
                          SessionCookieService sessionCookieService, OidcSessionService oidcSessionService,
                          AppProperties appProperties) {
        this.authService = authService;
        this.userService = userService;
        this.permissionResolver = permissionResolver;
        this.jwtService = jwtService;
        this.tokenBlacklistService = tokenBlacklistService;
        this.sessionCookieService = sessionCookieService;
        this.oidcSessionService = oidcSessionService;
        this.appProperties = appProperties;
    }

    /** 本地登录仅保留给 env 播种的初始管理员与 e2e 账号（初始管理员条款）；常规用户认证走 OIDC 联邦登录。 */
    @PostMapping("/login")
    public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request,
                                            HttpServletResponse response) {
        LoginResponse data = authService.login(request);
        sessionCookieService.set(response, data.getToken());
        return ApiResponse.ok(data);
    }

    /** OIDC 一次性码换会话：回调页持码调用；码无效/过期/已用按 COMMON_UNAUTHORIZED 未认证处理。 */
    @PostMapping("/oidc/exchange")
    public ApiResponse<LoginResponse> exchangeOidc(@Valid @RequestBody OidcExchangeRequest request,
                                                   HttpServletResponse response) {
        String jwt = oidcSessionService.consumeLoginCode(request.getCode());
        if (jwt == null) {
            throw new ServiceException(CommonErrorCodeEnum.COMMON_UNAUTHORIZED);
        }
        Long userId = Long.valueOf(jwtService.parse(jwt).getSubject());
        UserEntity user = userService.getByIdOrThrow(userId);
        sessionCookieService.set(response, jwt);
        return ApiResponse.ok(authService.completeOidcLogin(jwt, user));
    }

    @PostMapping("/logout")
    public ApiResponse<LogoutResponse> logout(HttpServletRequest request, HttpServletResponse response) {
        String token = resolveSessionToken(request);
        String endSessionUrl = null;
        if (token != null) {
            try {
                var claims = jwtService.parse(token);
                // 拉黑当前凭据：Redis 持久化（重启不失效），不可用时进程内兜底
                tokenBlacklistService.revoke(claims, token);
                Long userId = Long.valueOf(claims.getSubject());
                oidcSessionService.clearIdToken(userId);
                // OIDC 用户附联邦登出地址：前端清完本地态后跳 IdP end_session
                endSessionUrl = oidcSessionService.buildEndSessionUrl(userId, appProperties.getBaseUrl());
            } catch (Exception e) {
                // 无效/过期凭据无需拉黑与联邦登出；会话 Cookie 仍需清除
            }
        }
        sessionCookieService.clear(response);
        return ApiResponse.ok(new LogoutResponse(endSessionUrl));
    }

    @GetMapping("/me")
    public ApiResponse<UserView> me() {
        UserEntity user = userService.getByIdOrThrow(SecurityUtils.currentUserId());
        UserView view = userService.toView(user);
        List<String> perms = permissionResolver.resolveGlobal(user.getRole())
                .stream().map(Enum::name).sorted().collect(Collectors.toList());
        view.setPermissions(perms);
        return ApiResponse.ok(view);
    }

    /** 会话凭据解析：Bearer 头（API/e2e）优先，浏览器 Cookie 兜底，与认证过滤器同序。 */
    private String resolveSessionToken(HttpServletRequest request) {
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
