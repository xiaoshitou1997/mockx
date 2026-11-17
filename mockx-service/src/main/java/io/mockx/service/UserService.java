package io.mockx.service;

import io.mockx.enums.UserRole;
import io.mockx.util.PageUtils;
import io.mockx.enums.UserStatus;
import io.mockx.exception.BizException;
import io.mockx.exception.ErrorCode;
import io.mockx.dto.PageResult;
import io.mockx.dto.auth.ChangePasswordRequest;
import io.mockx.dto.user.CreateUserRequest;
import io.mockx.dto.user.UpdateUserRequest;
import io.mockx.dto.user.UserView;
import io.mockx.entity.UserEntity;
import io.mockx.entity.RoleEntity;
import io.mockx.repository.UserRepository;
import org.apache.commons.lang3.StringUtils;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final ServerManager serverManager;
    private final io.mockx.repository.RoleRepository roleRepository;

    public UserService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       ServerManager serverManager,
                       io.mockx.repository.RoleRepository roleRepository) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.serverManager = serverManager;
        this.roleRepository = roleRepository;
    }

    public UserEntity getByUsername(String username) {
        return userRepository.findByUsername(username);
    }

    public UserEntity getByIdOrThrow(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> BizException.of(ErrorCode.USER_NOT_FOUND));
    }

    @Transactional
    public UserEntity register(String username, String rawPassword, String name) {
        ensureUsernameAvailable(username);
        UserEntity user = new UserEntity();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setName(name);
        user.setRole("USER");
        user.setStatus(UserStatus.ENABLED);
        userRepository.save(user);
        return user;
    }

    @Transactional
    public UserView create(CreateUserRequest request) {
        UserEntity user = register(request.getUsername(), request.getPassword(), request.getName());
        if (request.getRole() != null && !request.getRole().trim().isEmpty()) {
            applyRole(user, request.getRole().trim());
        }
        userRepository.save(user);
        return toView(user);
    }

    /** 创建/编辑用户时分配角色：角色名必须存在于角色表（RBAC，2026-09-16）。 */
    private void applyRole(UserEntity user, String roleName) {
        if ("ADMIN".equals(roleName)) {
            // ADMIN 为系统内置全局角色，仅系统播种路径可授予；管理员不能创建/提权其他管理员（PRD F01）
            throw BizException.of(ErrorCode.FORBIDDEN);
        }
        RoleEntity role = roleRepository.findByName(roleName)
                .orElseThrow(() -> BizException.of(ErrorCode.BAD_REQUEST));
        user.setRole(role.getName());
    }

    @Transactional
    public UserView update(Long id, UpdateUserRequest request) {
        UserEntity user = getByIdOrThrow(id);
        user.setName(request.getName());
        if (request.getRole() != null && !request.getRole().trim().isEmpty()) {
            if ("ADMIN".equals(user.getRole())) {
                throw BizException.of(ErrorCode.FORBIDDEN); // ADMIN 用户角色不可变更
            }
            applyRole(user, request.getRole().trim());
        }
        userRepository.save(user);
        return toView(user);
    }

    @Transactional
    public void resetPassword(Long id, String newPassword) {
        UserEntity user = getByIdOrThrow(id);
        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);
    }

    @Transactional
    public void changePassword(Long userId, ChangePasswordRequest request) {
        UserEntity user = getByIdOrThrow(userId);
        if (!passwordEncoder.matches(request.getOldPassword(), user.getPassword())) {
            throw BizException.of(ErrorCode.OLD_PASSWORD_WRONG);
        }
        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);
    }

    @Transactional
    public UserView setStatus(Long id, boolean enabled) {
        UserEntity user = getByIdOrThrow(id);
        if ("ADMIN".equals(user.getRole())) {
            throw BizException.of(ErrorCode.ADMIN_CANNOT_DISABLE);
        }
        user.setStatus(enabled ? UserStatus.ENABLED : UserStatus.DISABLED);
        userRepository.save(user);
        if (!enabled) {
            // 禁用用户后，其运行中的 Server 自动停止
            serverManager.stopAllOfUser(id);
        }
        return toView(user);
    }

    public PageResult<UserView> page(long page, long size, String status) {
        return page(page, size, status, null);
    }

    public PageResult<UserView> page(long page, long size, String status, String keyword) {
        Pageable pageable = PageUtils.of(page, size, Sort.by(Sort.Direction.DESC, "id"));
        UserStatus statusFilter = null;
        if (StringUtils.isNotBlank(status)) {
            try {
                statusFilter = UserStatus.valueOf(status.trim().toUpperCase());
            } catch (IllegalArgumentException exception) {
                throw BizException.of(ErrorCode.INVALID_USER_STATUS);
            }
        }
        String keywordFilter = StringUtils.trimToNull(keyword);
        Page<UserEntity> result;
        if (keywordFilter != null) {
            // 搜索必须走服务端分页：前端只过滤当前页会漏掉其他页的匹配用户
            result = userRepository.search(statusFilter, keywordFilter, pageable);
        } else if (statusFilter == null) {
            result = userRepository.findAll(pageable);
        } else {
            result = userRepository.findByStatus(statusFilter, pageable);
        }
        List<UserView> views = result.getContent().stream().map(this::toView).collect(Collectors.toList());
        return new PageResult<>(result.getTotalElements(), page, size, views);
    }

    private void ensureUsernameAvailable(String username) {
        if (userRepository.countByUsername(username) > 0) {
            throw BizException.of(ErrorCode.USERNAME_EXISTS);
        }
    }

    public UserView toView(UserEntity user) {
        return new UserView(user.getId(), user.getUsername(), user.getName(),
                user.getRole(), user.getStatus().name(), user.getCreatedAt(), null);
    }
}
