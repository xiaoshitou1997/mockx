package io.mockx.service;

import io.mockx.common.error.CommonErrorCodeEnum;
import io.mockx.enums.UserStatus;
import io.mockx.common.error.ServiceException;
import io.mockx.dto.auth.LoginRequest;
import io.mockx.dto.auth.LoginResponse;
import io.mockx.dto.user.GetCurrentUserResponse;
import io.mockx.entity.UserEntity;
import io.mockx.config.AppProperties;
import io.mockx.config.AdminProperties;
import io.mockx.config.E2eProperties;
import io.mockx.security.JwtService;
import io.mockx.security.OidcSessionService;
import io.mockx.security.PermissionResolver;
import io.mockx.security.SecurityUtils;
import io.mockx.security.TokenBlacklistService;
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

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserService userService;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final PermissionResolver permissionResolver;
    private final OidcSessionService oidcSessionService;
    private final TokenBlacklistService tokenBlacklistService;
    private final AppProperties appProperties;
    private final PermissionTreeService permissionTreeService;
    private final AdminProperties adminProperties;
    private final E2eProperties e2eProperties;

    private final Map<String, Integer> failWindows = new ConcurrentHashMap<>();
    private final Map<String, Long> failWindowStart = new ConcurrentHashMap<>();
    private static final Duration FAIL_WINDOW = Duration.ofMinutes(15);
    private static final int FAIL_LIMIT = 10;

    public AuthService(UserService userService, PasswordEncoder passwordEncoder,
                       JwtService jwtService, PermissionResolver permissionResolver,
                       OidcSessionService oidcSessionService,
                       TokenBlacklistService tokenBlacklistService,
                       AppProperties appProperties,
                       PermissionTreeService permissionTreeService,
                       AdminProperties adminProperties,
                       E2eProperties e2eProperties) {
        this.userService = userService;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.permissionResolver = permissionResolver;
        this.oidcSessionService = oidcSessionService;
        this.tokenBlacklistService = tokenBlacklistService;
        this.appProperties = appProperties;
        this.permissionTreeService = permissionTreeService;
        this.adminProperties = adminProperties;
        this.e2eProperties = e2eProperties;
    }

    public LoginResponse login(LoginRequest request) {
        String throttleKey = StringUtils.lowerCase(StringUtils.defaultString(request.getUsername()));
        if (isThrottled(throttleKey)) {
            log.warn("Login throttled: username={}", throttleKey);
            throw new ServiceException(CommonErrorCodeEnum.COMMON_LOGIN_FAILED);
        }
        if (!allowsLocalLogin(request.getUsername())) {
            log.warn("Local password login rejected for a non-seeded account: username={}", request.getUsername());
            throw new ServiceException(CommonErrorCodeEnum.COMMON_LOGIN_FAILED);
        }
        UserEntity user = userService.findByUsername(request.getUsername());
        if (user == null || !passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            recordFailure(throttleKey);
            throw new ServiceException(CommonErrorCodeEnum.COMMON_LOGIN_FAILED);
        }
        failWindows.remove(throttleKey);
        failWindowStart.remove(throttleKey);
        if (user.getStatus() == UserStatus.DISABLED) {
            log.warn("Login rejected for a disabled account: username={}", request.getUsername());
            throw new ServiceException(CommonErrorCodeEnum.COMMON_LOGIN_FAILED);
        }
        return toLoginResponse(user);
    }

    private boolean allowsLocalLogin(String username) {
        if (username == null) {
            return false;
        }
        if (username.equalsIgnoreCase(adminProperties.getUsername())) {
            return true;
        }
        return e2eProperties.isEnabled() && username.equalsIgnoreCase(e2eProperties.getUsername());
    }

    public LoginResponse completeOidcLogin(String jwt, UserEntity user) {
        return toLoginResponse(user, jwt);
    }

    public LoginResponse issueE2eToken(String channelPassword, String username) {
        if (!e2eProperties.isEnabled() || StringUtils.isBlank(e2eProperties.getPassword())
                || !e2eProperties.getPassword().equals(channelPassword)) {
            throw new ServiceException(CommonErrorCodeEnum.COMMON_UNAUTHORIZED);
        }
        UserEntity user = userService.findByUsername(username);
        if (user == null || user.getStatus() == UserStatus.DISABLED) {
            throw new ServiceException(CommonErrorCodeEnum.COMMON_LOGIN_FAILED);
        }
        return toLoginResponse(user);
    }

    public LoginResponse exchangeOidcCode(String code) {
        String jwt = oidcSessionService.consumeLoginCode(code);
        if (jwt == null) {
            throw new ServiceException(CommonErrorCodeEnum.COMMON_UNAUTHORIZED);
        }
        Long userId = Long.valueOf(jwtService.parse(jwt).getSubject());
        UserEntity user = userService.getByIdOrThrow(userId);
        return toLoginResponse(user, jwt);
    }

    public String logout(String token) {
        if (token == null) {
            return null;
        }
        try {
            var claims = jwtService.parse(token);
            tokenBlacklistService.revoke(claims, token);
            Long userId = Long.valueOf(claims.getSubject());
            oidcSessionService.clearIdToken(userId);
            return oidcSessionService.buildEndSessionUrl(userId, appProperties.getBaseUrl());
        } catch (Exception e) {
            log.debug("Logout skipped for an invalid credential: {}", e.getMessage());
            return null;
        }
    }

    public GetCurrentUserResponse currentUser() {
        UserEntity user = userService.getByIdOrThrow(SecurityUtils.currentUserId());
        List<String> permissions = permissionResolver.resolveGlobal(user.getRole()).stream().sorted().collect(Collectors.toList());
        return new GetCurrentUserResponse(user.getId(), user.getUsername(), user.getName(), user.getRole(),
                user.getStatus().name(), user.getCreatedAt(), permissions, permissionTreeService.navigation(user.getRole()));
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

    private LoginResponse toLoginResponse(UserEntity user) {
        String token = jwtService.generate(user.getId(), user.getUsername(), user.getRole());
        return toLoginResponse(user, token);
    }

    private LoginResponse toLoginResponse(UserEntity user, String token) {
        Set<String> permissions = permissionResolver.resolveGlobal(user.getRole());
        List<String> permissionList = permissions.stream().sorted().collect(Collectors.toList());
        return new LoginResponse(token, user.getId(), user.getUsername(), user.getName(),
                user.getRole(), permissionList, permissionTreeService.navigation(user.getRole()));
    }
}
