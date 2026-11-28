package io.mockx.service;

import io.mockx.common.error.CommonErrorCodeEnum;
import io.mockx.enums.Permission;
import io.mockx.enums.UserStatus;
import io.mockx.common.error.ServiceException;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.dto.auth.LoginRequest;
import io.mockx.dto.auth.LoginResponse;
import io.mockx.entity.UserEntity;
import io.mockx.security.JwtService;
import io.mockx.security.PermissionResolver;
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

    /** 登录失败计数（按用户名）：窗口期内超阈值拒绝，防在线撞库/口令爆破；进程内实现，不依赖 Redis。 */
    private final Map<String, Integer> failWindows = new ConcurrentHashMap<>();
    private final Map<String, Long> failWindowStart = new ConcurrentHashMap<>();
    private static final Duration FAIL_WINDOW = Duration.ofMinutes(15);
    private static final int FAIL_LIMIT = 10;

    public AuthService(UserService userService, PasswordEncoder passwordEncoder,
                       JwtService jwtService, PermissionResolver permissionResolver) {
        this.userService = userService;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.permissionResolver = permissionResolver;
    }

    /** 本地登录仅用于 env 播种账号（初始管理员/e2e）：失败统一 COMMON_LOGIN_FAILED，不区分账号不存在与凭据错误。 */
    public LoginResponse login(LoginRequest request) {
        String throttleKey = StringUtils.lowerCase(StringUtils.defaultString(request.getUsername()));
        if (isThrottled(throttleKey)) {
            // 超限按未认证处理（不暴露账号是否存在），并留痕便于运维观测
            log.warn("Login throttled: username={}", throttleKey);
            throw new ServiceException(CommonErrorCodeEnum.COMMON_LOGIN_FAILED);
        }
        UserEntity user = userService.getByUsername(request.getUsername());
        if (user == null || !passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            recordFailure(throttleKey);
            throw new ServiceException(CommonErrorCodeEnum.COMMON_LOGIN_FAILED);
        }
        failWindows.remove(throttleKey);
        failWindowStart.remove(throttleKey);
        if (user.getStatus() == UserStatus.DISABLED) {
            throw new ServiceException(MockxErrorCodeEnum.USER_DISABLED);
        }
        return toLoginResponse(user);
    }

    /** OIDC 一次性码换会话：码由 OidcLoginSuccessHandler 签发，此处消费并组装登录态。 */
    public LoginResponse completeOidcLogin(String jwt, UserEntity user) {
        return toLoginResponse(user, jwt);
    }

    /** 登录态组装：签发新 JWT + 权限点列表；login 与 OIDC 换码共用同一出口。 */
    /** 窗口期内失败次数是否已超限。 */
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

    /** 记录一次失败；窗口过期则重置计数。 */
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
        Set<Permission> permissions = permissionResolver.resolveGlobal(user.getRole());
        List<String> permissionList = permissions.stream().map(Enum::name).sorted().collect(Collectors.toList());
        return new LoginResponse(token, user.getId(), user.getUsername(), user.getName(),
                user.getRole(), permissionList);
    }
}
