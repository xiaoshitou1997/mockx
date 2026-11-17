package io.mockx.service;

import io.mockx.enums.Permission;
import io.mockx.enums.UserStatus;
import io.mockx.exception.BizException;
import io.mockx.exception.ErrorCode;
import io.mockx.dto.auth.LoginRequest;
import io.mockx.dto.auth.LoginResponse;
import io.mockx.dto.auth.RegisterRequest;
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

    public LoginResponse register(RegisterRequest request) {
        UserEntity user = userService.register(request.getUsername(), request.getPassword(), request.getName());
        return login(new LoginRequest(request.getUsername(), request.getPassword()));
    }

    public LoginResponse login(LoginRequest request) {
        UserEntity user = userService.getByUsername(request.getUsername());
        if (user == null || !passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw BizException.of(ErrorCode.LOGIN_FAILED);
        }
        if (user.getStatus() == UserStatus.DISABLED) {
            throw BizException.of(ErrorCode.USER_DISABLED);
        }
        String token = jwtService.generate(user.getId(), user.getUsername(), user.getRole());
        Set<Permission> permissions = permissionResolver.resolveGlobal(user.getRole());
        List<String> permissionList = permissions.stream().map(Enum::name).sorted().collect(Collectors.toList());
        return new LoginResponse(token, user.getId(), user.getUsername(), user.getName(),
                user.getRole(), permissionList);
    }
}
