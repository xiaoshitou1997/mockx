package io.mockx.service.service;

import io.mockx.common.error.CommonErrorCodeEnum;
import io.mockx.common.error.Asserts;
import io.mockx.service.entity.AdminAccountEntity;
import io.mockx.service.repository.AdminAccountRepository;
import io.mockx.service.entity.enums.UserStatusEnum;
import io.mockx.service.exception.AdminErrorCodeEnum;
import io.mockx.service.request.auth.ChangePasswordReq;
import io.mockx.service.request.auth.LoginReq;
import io.mockx.service.response.admin.AdminLoginResp;
import io.mockx.service.response.admin.AdminMeResp;
import io.mockx.service.service.security.JwtService;
import io.mockx.service.service.security.SecurityUtils;
import io.mockx.service.service.security.TokenBlacklistService;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;


/**
 * 管理端认证服务：administrators 表账号的登录/登出/当前身份/改密。
 * 失败节流与业务侧同参数（15 分钟窗口 10 次），但窗口键独立（admin: 前缀），互不挤占。
 */
@Service
public class AdminAuthService {

    private static final Logger log = LoggerFactory.getLogger(AdminAuthService.class);

    private final AdminAccountRepository adminAccountRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final TokenBlacklistService tokenBlacklistService;

    private final Map<String, Integer> failWindows = new ConcurrentHashMap<>();
    private final Map<String, Long> failWindowStart = new ConcurrentHashMap<>();
    private static final Duration FAIL_WINDOW = Duration.ofMinutes(15);
    private static final int FAIL_LIMIT = 10;

    public AdminAuthService(AdminAccountRepository adminAccountRepository, PasswordEncoder passwordEncoder,
                            JwtService jwtService, TokenBlacklistService tokenBlacklistService) {
        this.adminAccountRepository = adminAccountRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.tokenBlacklistService = tokenBlacklistService;
    }

    public AdminLoginResp login(LoginReq request) {
        String throttleKey = "admin:" + StringUtils.lowerCase(StringUtils.defaultString(request.getUsername()));
        Asserts.isTrue(!isThrottled(throttleKey), CommonErrorCodeEnum.COMMON_LOGIN_FAILED);
        AdminAccountEntity admin = adminAccountRepository.findByUsername(request.getUsername());
        boolean credentialValid = admin != null
                && passwordEncoder.matches(request.getPassword(), admin.getPassword());
        if (!credentialValid) {
            recordFailure(throttleKey);
        }
        Asserts.isTrue(credentialValid, CommonErrorCodeEnum.COMMON_LOGIN_FAILED);
        failWindows.remove(throttleKey);
        failWindowStart.remove(throttleKey);
        Asserts.isTrue(admin.getStatus() != UserStatusEnum.DISABLED, CommonErrorCodeEnum.COMMON_LOGIN_FAILED);
        admin.setLastLoginAt(Instant.now());
        adminAccountRepository.save(admin);
        String token = jwtService.generateAdmin(admin.getId(), admin.getUsername(), admin.getRole().name());
        return new AdminLoginResp(token, admin.getId(), admin.getUsername(), admin.getName(),
                admin.getRole().name(), admin.getStatus().name());
    }

    public void logout(String token) {
        if (token == null) {
            return;
        }
        try {
            var claims = jwtService.parse(token);
            if ("ADMIN".equals(claims.get("principalType", String.class))) {
                tokenBlacklistService.revoke(claims, token);
            }
        } catch (Exception e) {
            log.debug("Admin logout skipped for an invalid credential: {}", e.getMessage());
        }
    }

    public AdminMeResp me() {
        AdminAccountEntity admin = adminAccountRepository.findById(SecurityUtils.currentUserId())
                .orElseThrow(() -> Asserts.fail(CommonErrorCodeEnum.COMMON_UNAUTHORIZED));
        return new AdminMeResp(admin.getId(), admin.getUsername(), admin.getName(),
                admin.getRole().name(), admin.getStatus().name());
    }

    public void changePassword(ChangePasswordReq request) {
        AdminAccountEntity admin = adminAccountRepository.findById(SecurityUtils.currentUserId())
                .orElseThrow(() -> Asserts.fail(CommonErrorCodeEnum.COMMON_UNAUTHORIZED));
        Asserts.isTrue(passwordEncoder.matches(request.getOldPassword(), admin.getPassword()),
                CommonErrorCodeEnum.COMMON_LOGIN_FAILED);
        if (admin.getRole() == io.mockx.service.entity.enums.AdminRoleEnum.SUPER) {
            throw Asserts.fail(AdminErrorCodeEnum.ADMIN_PASSWORD_RESET_FORBIDDEN);
        }
        admin.setPassword(passwordEncoder.encode(request.getNewPassword()));
        adminAccountRepository.save(admin);
    }

    private boolean isThrottled(String key) {
        if (key.equals("admin:")) {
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
        long now = System.currentTimeMillis();
        Long start = failWindowStart.get(key);
        if (start == null || now - start > FAIL_WINDOW.toMillis()) {
            failWindowStart.put(key, now);
            failWindows.put(key, 1);
            return;
        }
        failWindows.merge(key, 1, Integer::sum);
    }
}
