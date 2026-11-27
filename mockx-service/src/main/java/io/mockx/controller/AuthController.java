package io.mockx.controller;

import io.mockx.ApiResponse;
import io.mockx.dto.auth.ChangePasswordRequest;
import io.mockx.dto.auth.LoginRequest;
import io.mockx.dto.auth.LoginResponse;
import io.mockx.dto.auth.RegisterRequest;
import io.mockx.dto.user.UserView;
import io.mockx.entity.UserEntity;
import io.mockx.security.JwtService;
import io.mockx.security.PermissionResolver;
import io.mockx.security.SecurityUtils;
import io.mockx.security.TokenBlacklistService;
import io.mockx.service.AuthService;
import io.mockx.service.UserService;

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

    public AuthController(AuthService authService, UserService userService, PermissionResolver permissionResolver,
                          JwtService jwtService, TokenBlacklistService tokenBlacklistService) {
        this.authService = authService;
        this.userService = userService;
        this.permissionResolver = permissionResolver;
        this.jwtService = jwtService;
        this.tokenBlacklistService = tokenBlacklistService;
    }

    @PostMapping("/register")
    public ApiResponse<LoginResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ApiResponse.ok(authService.register(request));
    }

    @PostMapping("/login")
    public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.ok(authService.login(request));
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(jakarta.servlet.http.HttpServletRequest request) {
        // 拉黑当前 token：Redis 持久化（重启不失效），不可用时进程内兜底
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7);
            try {
                tokenBlacklistService.revoke(jwtService.parse(token), token);
            } catch (Exception ignored) {
                // 非法 token 无需拉黑
            }
        }
        return ApiResponse.ok();
    }

    @PostMapping("/change-password")
    public ApiResponse<Void> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        userService.changePassword(SecurityUtils.currentUserId(), request);
        return ApiResponse.ok();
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
}
