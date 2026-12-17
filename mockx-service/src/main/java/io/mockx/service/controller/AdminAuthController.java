package io.mockx.service.controller;

import io.mockx.common.web.Result;
import io.mockx.service.request.auth.ChangePasswordReq;
import io.mockx.service.request.auth.LoginReq;
import io.mockx.service.response.admin.AdminLoginResp;
import io.mockx.service.response.admin.AdminMeResp;
import io.mockx.service.service.AdminAuthService;
import io.mockx.service.service.security.SessionCookieService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;


/**
 * 管理端认证入口（/admin-api/auth）：与用户端 /api/auth 完全独立的账号表、令牌类型与 cookie。
 */
@RestController
@RequestMapping("/admin-api/auth")
public class AdminAuthController {

    private final AdminAuthService adminAuthService;
    private final SessionCookieService sessionCookieService;

    public AdminAuthController(AdminAuthService adminAuthService, SessionCookieService sessionCookieService) {
        this.adminAuthService = adminAuthService;
        this.sessionCookieService = sessionCookieService;
    }

    @Operation(summary = "管理员账号密码登录并下发管理会话令牌")
    @PostMapping("/login")
    public Result<AdminLoginResp> login(@Valid @RequestBody LoginReq request, HttpServletResponse response) {
        AdminLoginResp resp = adminAuthService.login(request);
        sessionCookieService.setAdmin(response, resp.getToken());
        return Result.success(resp);
    }

    @Operation(summary = "退出管理会话并吊销令牌")
    @PostMapping("/logout")
    public Result<Void> logout(HttpServletRequest request, HttpServletResponse response) {
        adminAuthService.logout(SessionCookieService.adminToken(request));
        sessionCookieService.clearAdmin(response);
        return Result.success(null);
    }

    @Operation(summary = "查询当前管理员身份")
    @GetMapping("/me")
    public Result<AdminMeResp> me() {
        return Result.success(adminAuthService.me());
    }

    @Operation(summary = "修改当前管理员登录密码（SUPER 账号由环境托管禁止改密）")
    @PutMapping("/password")
    public Result<Void> changePassword(@Valid @RequestBody ChangePasswordReq request) {
        adminAuthService.changePassword(request);
        return Result.success(null);
    }
}
