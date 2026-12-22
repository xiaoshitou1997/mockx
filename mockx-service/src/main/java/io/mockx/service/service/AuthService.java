package io.mockx.service.service;

import io.mockx.common.error.CommonErrorCodeEnum;
import io.mockx.common.error.Asserts;
import io.mockx.service.entity.WorkspaceEntity;
import io.mockx.service.entity.enums.UserStatusEnum;
import io.mockx.service.exception.UserErrorCodeEnum;
import io.mockx.service.repository.WorkspaceRepository;
import io.mockx.service.request.auth.ChangePasswordReq;
import io.mockx.service.request.auth.RegisterReq;
import io.mockx.service.request.auth.UpdateProfileReq;
import io.mockx.service.request.auth.LoginReq;
import io.mockx.service.response.permission.NavigationEntry;
import io.mockx.service.response.auth.LoginResp;
import io.mockx.service.response.user.GetCurrentUserResp;
import io.mockx.service.entity.UserEntity;
import io.mockx.service.service.security.JwtService;
import io.mockx.service.service.security.SecurityUtils;
import io.mockx.service.service.security.TokenBlacklistService;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import io.mockx.service.service.UserService;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserService userService;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final TokenBlacklistService tokenBlacklistService;
    private final SettingsService settingsService;
    private final WorkspaceRepository workspaceRepository;
    private final AuditLogService auditLogService;

    private final Map<String, Integer> failWindows = new ConcurrentHashMap<>();
    private final Map<String, Long> failWindowStart = new ConcurrentHashMap<>();
    private static final Duration FAIL_WINDOW = Duration.ofMinutes(15);
    private static final int FAIL_LIMIT = 10;

    public AuthService(UserService userService, PasswordEncoder passwordEncoder,
                       JwtService jwtService, TokenBlacklistService tokenBlacklistService,
                       SettingsService settingsService, WorkspaceRepository workspaceRepository,
                       AuditLogService auditLogService) {
        this.userService = userService;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.tokenBlacklistService = tokenBlacklistService;
        this.settingsService = settingsService;
        this.workspaceRepository = workspaceRepository;
        this.auditLogService = auditLogService;
    }

    /**
     * 自助注册（平台设计 D2，注册即登录）：开关检查（关闭 109006）→建用户（USER/ENABLED，
     * 查重 109002 复用管理员建用户链）→同事务创建个人工作区（name=username，与缺省工作区
     * 解析语义天然一致）→审计 REGISTER→下发会话令牌与导航。
     */
    @Transactional
    public LoginResp register(RegisterReq request) {
        Asserts.isTrue(settingsService.registrationEnabled(), UserErrorCodeEnum.USER_REGISTRATION_DISABLED);
        UserEntity user = userService.register(request.getUsername(), request.getPassword(),
                StringUtils.defaultIfBlank(request.getName(), request.getUsername()));
        WorkspaceEntity workspace = new WorkspaceEntity();
        // 注册即登录：初始名用中性缺省值 default（2026-12-21 用户裁决），不绑用户身份，可在工作区设置改名
        workspace.setName("default");
        workspace.setUserId(user.getId());
        workspaceRepository.save(workspace);
        // 注册请求匿名（无 principal），审计操作者=新注册用户本人，走显式通道
        auditLogService.recordRegister(workspace.getId(), user.getId(), user.getUsername());
        return toLoginResponse(user);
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
        // 方案 A+：菜单按角色互斥——管理台角色不下发业务导航（前端为其追加拍扁管理台菜单与「管理台」徽标）
        return new GetCurrentUserResp(user.getId(), user.getUsername(), user.getName(), user.getRole(),
                user.getStatus(), user.getCreatedAt(), SecurityUtils.isAdmin() ? List.of() : FIXED_NAVIGATION);
    }

    public void updateProfile(UpdateProfileReq request) {
        Long userId = SecurityUtils.currentUserId();
        userService.updateName(userId, request.getName());
    }

    public void changePassword(ChangePasswordReq request) {
        Long userId = SecurityUtils.currentUserId();
        UserEntity user = userService.getByIdOrThrow(userId);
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

    /** 方案 A（2026-12-19 用户裁决）后经 UI-DESIGN §3.0（2026-12-22 三次裁决）升级为分组折叠：
     *  业务页二级=页面、一级=分组（groupLabelKey 经前端 i18n 渲染分组标题）；管理面菜单由前端分组追加。
     *  顺序按 UI-DESIGN V1.0 裁决 6：仪表盘→服务器→模板→对话→请求日志→API 密钥→变更历史。 */
    private static final List<NavigationEntry> FIXED_NAVIGATION = List.of(
            new NavigationEntry("platform:dashboard", "/dashboard", "Dashboard", "dashboard", "Overview"),
            new NavigationEntry("server:list", "/servers", "Servers", "servers", "Mock assets"),
            new NavigationEntry("template:list", "/templates", "Templates", "templates", "Mock assets"),
            new NavigationEntry("conversation:list", "/conversations", "Conversations", "conversations", "AI assistant"),
            new NavigationEntry("request_log:list", "/requests", "Request logs", "request-logs", "Observability"),
            new NavigationEntry("api_key:list", "/keys", "API keys", "api-keys", "Access"),
            new NavigationEntry("audit:list", "/audit", "Change history", "audit-logs", "Observability"));

    private LoginResp toLoginResponse(UserEntity user) {
        String token = jwtService.generate(user.getId(), user.getUsername(), user.getRole());
        return new LoginResp(token, user.getId(), user.getUsername(), user.getName(),
                user.getRole(), FIXED_NAVIGATION);
    }
}
