package io.mockx.service.controller;

import io.mockx.service.entity.enums.AuditEventEnum;
import io.mockx.service.web.Audited;

import io.mockx.common.web.Result;
import io.mockx.service.request.auth.ChangePasswordReq;
import io.mockx.service.request.auth.RegisterReq;
import io.mockx.service.request.auth.UpdateProfileReq;
import org.springframework.web.bind.annotation.PutMapping;
import io.mockx.service.request.auth.LoginReq;
import io.mockx.service.response.auth.LoginResp;
import io.mockx.service.response.user.GetCurrentUserResp;
import io.mockx.service.service.security.SessionCookieService;
import io.mockx.service.service.AuthService;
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
    public Result<LoginResp> login(@Valid @RequestBody LoginReq request, HttpServletResponse response) {
        LoginResp data = authService.login(request);
        sessionCookieService.set(response, data.getToken());
        return Result.success(data);
    }

    @Operation(summary = "自助注册并登录（注册即登录；开关关闭时 109006）")
    @PostMapping("/register")
    public Result<LoginResp> register(@Valid @RequestBody RegisterReq request, HttpServletResponse response) {
        LoginResp data = authService.register(request);
        sessionCookieService.set(response, data.getToken());
        return Result.success(data);
    }

    @Operation(summary = "退出登录并吊销当前会话")
    @PostMapping("/logout")
    public Result<Void> logout(HttpServletRequest request, HttpServletResponse response) {
        authService.logout(resolveSessionToken(request));
        sessionCookieService.clear(response);
        return Result.success();
    }

    @Operation(summary = "修改当前登录用户的显示姓名")
    @Audited(AuditEventEnum.USER_PROFILE_UPDATE)
    @PutMapping("/profile")
    public Result<Void> updateProfile(@Valid @RequestBody UpdateProfileReq request) {
        authService.updateProfile(request);
        return Result.success();
    }

    @Operation(summary = "修改当前登录用户的登录密码")
    @Audited(AuditEventEnum.USER_PASSWORD_CHANGE)
    @PostMapping("/password")
    public Result<Void> changePassword(@Valid @RequestBody ChangePasswordReq request) {
        authService.changePassword(request);
        return Result.success();
    }

    @Operation(summary = "查询当前登录用户的身份、权限与导航")
    @GetMapping("/me")
    public Result<GetCurrentUserResp> me() {
        return Result.success(authService.getCurrentUser());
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
