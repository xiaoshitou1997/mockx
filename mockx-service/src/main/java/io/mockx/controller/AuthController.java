package io.mockx.controller;

import io.mockx.dto.auth.IssueE2eTokenRequest;
import io.mockx.dto.auth.LoginRequest;
import io.mockx.dto.auth.LoginResponse;
import io.mockx.dto.auth.LogoutResponse;
import io.mockx.dto.auth.OidcExchangeRequest;
import io.mockx.dto.user.GetCurrentUserResponse;
import io.mockx.security.SessionCookieService;
import io.mockx.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final SessionCookieService sessionCookieService;

    public AuthController(AuthService authService, SessionCookieService sessionCookieService) {
        this.authService = authService;
        this.sessionCookieService = sessionCookieService;
    }

    @Operation(summary = "账号密码登录并下发会话令牌")
    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request, HttpServletResponse response) {
        LoginResponse data = authService.login(request);
        sessionCookieService.set(response, data.getToken());
        return data;
    }

    @Operation(summary = "e2e 专用：按通道口令为指定账号签发会话令牌（仅测试环境开启）")
    @PostMapping("/e2e/token")
    public LoginResponse issueE2eToken(@Valid @RequestBody IssueE2eTokenRequest request) {
        return authService.issueE2eToken(request.getPassword(), request.getUsername());
    }

    @Operation(summary = "用 OIDC 授权码换取会话令牌")
    @PostMapping("/oidc/exchange")
    public LoginResponse exchangeOidc(@Valid @RequestBody OidcExchangeRequest request, HttpServletResponse response) {
        LoginResponse data = authService.exchangeOidcCode(request.getCode());
        sessionCookieService.set(response, data.getToken());
        return data;
    }

    @Operation(summary = "退出登录并吊销当前会话")
    @PostMapping("/logout")
    public LogoutResponse logout(HttpServletRequest request, HttpServletResponse response) {
        String endSessionUrl = authService.logout(resolveSessionToken(request));
        sessionCookieService.clear(response);
        return new LogoutResponse(endSessionUrl);
    }

    @Operation(summary = "查询当前登录用户的身份、权限与导航")
    @GetMapping("/me")
    public GetCurrentUserResponse me() {
        return authService.currentUser();
    }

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
