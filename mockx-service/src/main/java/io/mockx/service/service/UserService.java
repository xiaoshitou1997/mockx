package io.mockx.service.service;

import io.mockx.service.response.user.CreateUserResp;
import io.mockx.common.util.PageUtils;
import io.mockx.service.enums.UserStatusEnum;
import io.mockx.common.error.Asserts;
import io.mockx.common.web.PageResp;
import io.mockx.service.request.user.CreateUserReq;
import io.mockx.service.request.user.UpdateUserReq;
import io.mockx.service.response.user.PageUserItem;
import io.mockx.service.entity.UserEntity;
import io.mockx.service.entity.RoleEntity;
import io.mockx.service.repository.UserRepository;
import org.apache.commons.lang3.StringUtils;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import io.mockx.service.repository.RoleRepository;
import io.mockx.service.exception.AdminErrorCodeEnum;
import io.mockx.service.exception.RoleErrorCodeEnum;
import io.mockx.service.exception.UserErrorCodeEnum;
import io.mockx.service.service.ServerManager;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final ServerManager serverManager;
    private final RoleRepository roleRepository;

    private static final String DEFAULT_ROLE = "USER";

    public UserService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       ServerManager serverManager,
                       RoleRepository roleRepository) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.serverManager = serverManager;
        this.roleRepository = roleRepository;
    }

    public UserEntity findByUsername(String username) {
        return userRepository.findByUsername(username);
    }

    public UserEntity getByIdOrThrow(Long id) {
        return Asserts.notNull(userRepository.findById(id).orElse(null), UserErrorCodeEnum.USER_NOT_FOUND);
    }

    @Transactional
    public UserEntity register(String username, String rawPassword, String name) {
        ensureUsernameAvailable(username);
        UserEntity user = new UserEntity();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setName(name);
        user.setRole(DEFAULT_ROLE);
        user.setStatus(UserStatusEnum.ENABLED);
        userRepository.save(user);
        return user;
    }

    @Transactional
    public UserEntity registerOidcUser(String username, String name, String roleName) {
        ensureUsernameAvailable(username);
        UserEntity user = new UserEntity();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(UUID.randomUUID().toString()));
        user.setName(name == null || name.isBlank() ? username : name);
        user.setRole(resolveRoleName(roleName));
        user.setStatus(UserStatusEnum.ENABLED);
        return userRepository.save(user);
    }

    private String resolveRoleName(String roleName) {
        if (roleName == null || roleName.isBlank()) {
            return DEFAULT_ROLE;
        }
        return roleRepository.findByName(roleName.trim()).map(role -> role.getName()).orElse(DEFAULT_ROLE);
    }

    @Transactional
    public CreateUserResp create(CreateUserReq request) {
        UserEntity user = register(request.getUsername(), request.getPassword(), request.getName());
        if (request.getRole() != null && !request.getRole().trim().isEmpty()) {
            applyRole(user, request.getRole().trim());
        }
        userRepository.save(user);
        return new CreateUserResp(user.getId());
    }

    private void applyRole(UserEntity user, String roleName) {
        Asserts.isTrue(!"ADMIN".equals(roleName), AdminErrorCodeEnum.ADMIN_ROLE_ASSIGN_FORBIDDEN);
        RoleEntity role = Asserts.notNull(roleRepository.findByName(roleName).orElse(null),
                RoleErrorCodeEnum.ROLE_NOT_FOUND);
        user.setRole(role.getName());
    }

    @Transactional
    public void updateName(Long id, String name) {
        UserEntity user = getByIdOrThrow(id);
        user.setName(name);
        userRepository.save(user);
    }

    @Transactional
    public void update(Long id, UpdateUserReq request) {
        UserEntity user = getByIdOrThrow(id);
        user.setName(request.getName());
        if (request.getRole() != null && !request.getRole().trim().isEmpty()) {
            Asserts.isTrue(!"ADMIN".equals(user.getRole()), AdminErrorCodeEnum.ADMIN_ACCOUNT_LOCKED);
            applyRole(user, request.getRole().trim());
        }
        userRepository.save(user);
    }

    @Transactional
    public void resetPassword(Long id, String newPassword) {
        UserEntity user = getByIdOrThrow(id);
        Asserts.isTrue(!"ADMIN".equals(user.getRole()), AdminErrorCodeEnum.ADMIN_PASSWORD_RESET_FORBIDDEN);
        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);
    }

    @Transactional

    public void enable(Long id) {
        setStatus(id, true);
    }

    public void disable(Long id) {
        setStatus(id, false);
    }
    private UserEntity setStatus(Long id, boolean enabled) {
        UserEntity user = getByIdOrThrow(id);
        Asserts.isTrue(!"ADMIN".equals(user.getRole()), AdminErrorCodeEnum.ADMIN_CANNOT_DISABLE);
        user.setStatus(enabled ? UserStatusEnum.ENABLED : UserStatusEnum.DISABLED);
        userRepository.save(user);
        if (!enabled) {
            afterCommit(() -> serverManager.stopAllOfUser(id));
        }
        return user;
    }

    private void afterCommit(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            action.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }

    @Transactional(readOnly = true)
    public PageResp<PageUserItem> page(long page, long size, UserStatusEnum status) {
        return page(page, size, status, null);
    }

    public PageResp<PageUserItem> page(long page, long size, UserStatusEnum status, String keyword) {
        Pageable pageable = PageUtils.of(page, size, Sort.by(Sort.Direction.DESC, "id"));
        UserStatusEnum statusFilter = status;
        String keywordFilter = StringUtils.trimToNull(keyword);
        var result = keywordFilter != null
                ? userRepository.search(statusFilter, keywordFilter, pageable)
                : statusFilter == null
                        ? userRepository.findAll(pageable)
                        : userRepository.findByStatus(statusFilter, pageable);
        return PageResp.of(result, this::toResponse);
    }

    /**
     * 按账号状态分组计数（筛选 Tabs 徽标）：与 page 的关键字语义一致
     * （空关键字 = 全量），关键字非空时 username/name like 过滤后再分组。
     */
    @Transactional(readOnly = true)
    public Map<String, Long> stats(String keyword) {
        String keywordFilter = StringUtils.trimToEmpty(keyword);
        Map<String, Long> result = new LinkedHashMap<>();
        for (Object[] row : userRepository.statsByKeyword(keywordFilter)) {
            result.put(((UserStatusEnum) row[0]).name(), ((Number) row[1]).longValue());
        }
        return result;
    }

    private void ensureUsernameAvailable(String username) {
        Asserts.isTrue(userRepository.countByUsername(username) == 0, UserErrorCodeEnum.USERNAME_EXISTS);
    }

    public PageUserItem toResponse(UserEntity user) {
        return new PageUserItem(user.getId(), user.getUsername(), user.getName(),
                user.getRole(), user.getStatus().name(), user.getCreatedAt());
    }
}
