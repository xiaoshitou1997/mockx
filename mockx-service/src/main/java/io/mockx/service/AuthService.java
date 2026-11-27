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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class AuthService {

    private final UserService userService;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final PermissionResolver permissionResolver;

    public AuthService(UserService userService, PasswordEncoder passwordEncoder,
                       JwtService jwtService, PermissionResolver permissionResolver) {
        this.userService = userService;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.permissionResolver = permissionResolver;
    }

    /** 本地登录仅用于 env 播种账号（初始管理员/e2e）：失败统一 COMMON_LOGIN_FAILED，不区分账号不存在与凭据错误。 */
    public LoginResponse login(LoginRequest request) {
        UserEntity user = userService.getByUsername(request.getUsername());
        if (user == null || !passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new ServiceException(CommonErrorCodeEnum.COMMON_LOGIN_FAILED);
        }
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
