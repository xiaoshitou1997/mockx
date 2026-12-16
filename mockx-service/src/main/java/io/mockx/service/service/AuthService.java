package io.mockx.service.service;

import io.mockx.common.error.CommonErrorCodeEnum;
import io.mockx.service.entity.enums.UserStatusEnum;
import io.mockx.service.request.auth.ChangePasswordReq;
import io.mockx.service.request.auth.UpdateProfileReq;
import io.mockx.service.exception.AdminErrorCodeEnum;
import io.mockx.common.error.Asserts;
import io.mockx.service.request.auth.LoginReq;
import io.mockx.service.response.auth.LoginResp;
import io.mockx.service.response.user.GetCurrentUserResp;
import io.mockx.service.entity.UserEntity;
import io.mockx.service.service.security.JwtService;
import io.mockx.service.service.security.PermissionResolver;
import io.mockx.service.service.security.SecurityUtils;
import io.mockx.service.service.security.TokenBlacklistService;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import io.mockx.service.service.PermissionTreeService;
import io.mockx.service.service.UserService;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserService userService;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final PermissionResolver permissionResolver;
    private final TokenBlacklistService tokenBlacklistService;
    private final PermissionTreeService permissionTreeService;

    private final Map<String, Integer> failWindows = new ConcurrentHashMap<>();
    private final Map<String, Long> failWindowStart = new ConcurrentHashMap<>();
    private static final Duration FAIL_WINDOW = Duration.ofMinutes(15);
    private static final int FAIL_LIMIT = 10;

    public AuthService(UserService userService, PasswordEncoder passwordEncoder,
                       JwtService jwtService, PermissionResolver permissionResolver,
                       TokenBlacklistService tokenBlacklistService,
                       PermissionTreeService permissionTreeService) {
        this.userService = userService;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.permissionResolver = permissionResolver;
        this.tokenBlacklistService = tokenBlacklistService;
        this.permissionTreeService = permissionTreeService;
    }

    public LoginResp login(LoginReq request) {
        String throttleKey = StringUtils.lowerCase(StringUtils.defaultString(request.getUsername()));
        boolean throttled = isThrottled(throttleKey);
        if (throttled) {
            log.warn("Login throttled: username={}", throttleKey);
        }
        Asserts.isTrue(!throttled, CommonErrorCodeEnum.COMMON_LOGIN_FAILED);
        UserEntity user = userService.findByUsername(request.getUsername());
        boolean credentialValid = user != null && passwordEncoder.matches(request.getPassword(), user.getPassword());
        if (!credentialValid) {
            recordFailure(throttleKey);
        }
        Asserts.isTrue(credentialValid, CommonErrorCodeEnum.COMMON_LOGIN_FAILED);
        failWindows.remove(throttleKey);
        failWindowStart.remove(throttleKey);
        boolean enabled = user.getStatus() != UserStatusEnum.DISABLED;
        if (!enabled) {
            log.warn("Login rejected for a disabled account: username={}", request.getUsername());
        }
        Asserts.isTrue(enabled, CommonErrorCodeEnum.COMMON_LOGIN_FAILED);
        return toLoginResponse(user);
    }

    public void logout(String token) {
        if (token == null) {
            return;
        }
        try {
            var claims = jwtService.parse(token);
            tokenBlacklistService.revoke(claims, token);
        } catch (Exception e) {
            log.debug("Logout skipped for an invalid credential: {}", e.getMessage());
        }
    }

    public GetCurrentUserResp getCurrentUser() {
        UserEntity user = userService.getByIdOrThrow(SecurityUtils.currentUserId());
        List<String> permissionCodes = permissionResolver.resolveGlobal(user.getRole()).stream().sorted().collect(Collectors.toList());
        return new GetCurrentUserResp(user.getId(), user.getUsername(), user.getName(), user.getRole(),
                user.getStatus(), user.getCreatedAt(), permissionCodes, permissionTreeService.getNavigation(user.getRole()));
    }

    public void updateProfile(UpdateProfileReq request) {
        Long userId = SecurityUtils.currentUserId();
        userService.updateName(userId, request.getName());
    }

    public void changePassword(ChangePasswordReq request) {
        Long userId = SecurityUtils.currentUserId();
        UserEntity user = userService.getByIdOrThrow(userId);
        Asserts.isTrue(!"ADMIN".equals(user.getRole()), AdminErrorCodeEnum.ADMIN_PASSWORD_RESET_FORBIDDEN);
        Asserts.isTrue(passwordEncoder.matches(request.getOldPassword(), user.getPassword()),
                CommonErrorCodeEnum.COMMON_LOGIN_FAILED);
        userService.resetPassword(userId, request.getNewPassword());
    }

    private boolean isThrottled(String key) {
        if (key.isEmpty()) {
            return false;
        }
        Long start = failWindowStart.get(key);
        if (start == null || System.currentTimeMillis() - start > FAIL_WINDOW.toMillis()) {
            failWindows.remove(key);
            failWindowStart.remove(key);
            return false;
        }
        Integer count = failWindows.get(key);
        return count != null && count >= FAIL_LIMIT;
    }

    private void recordFailure(String key) {
        if (key.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        failWindowStart.compute(key, (ignored, start) ->
                start == null || now - start > FAIL_WINDOW.toMillis() ? now : start);
        failWindows.merge(key, 1, Integer::sum);
    }

    private LoginResp toLoginResponse(UserEntity user) {
        Set<String> permissions = permissionResolver.resolveGlobal(user.getRole());
        List<String> permissionList = permissions.stream().sorted().collect(Collectors.toList());
        String token = jwtService.generate(user.getId(), user.getUsername(), user.getRole());
        return new LoginResp(token, user.getId(), user.getUsername(), user.getName(),
                user.getRole(), permissionList, permissionTreeService.getNavigation(user.getRole()));
    }
}
