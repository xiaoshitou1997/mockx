package io.mockx.service;

import io.mockx.util.PageUtils;
import io.mockx.enums.UserStatus;
import io.mockx.common.error.Asserts;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.common.web.Page;
import io.mockx.dto.user.CreateUserRequest;
import io.mockx.dto.user.UpdateUserRequest;
import io.mockx.dto.user.ListUserRow;
import io.mockx.entity.UserEntity;
import io.mockx.entity.RoleEntity;
import io.mockx.repository.UserRepository;
import org.apache.commons.lang3.StringUtils;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import io.mockx.repository.RoleRepository;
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
        return Asserts.notNull(userRepository.findById(id).orElse(null), MockxErrorCodeEnum.USER_NOT_FOUND);
    }

    @Transactional
    public UserEntity register(String username, String rawPassword, String name) {
        ensureUsernameAvailable(username);
        UserEntity user = new UserEntity();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setName(name);
        user.setRole(DEFAULT_ROLE);
        user.setStatus(UserStatus.ENABLED);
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
        user.setStatus(UserStatus.ENABLED);
        return userRepository.save(user);
    }

    private String resolveRoleName(String roleName) {
        if (roleName == null || roleName.isBlank()) {
            return DEFAULT_ROLE;
        }
        return roleRepository.findByName(roleName.trim()).map(role -> role.getName()).orElse(DEFAULT_ROLE);
    }

    @Transactional
    public ListUserRow create(CreateUserRequest request) {
        UserEntity user = register(request.getUsername(), request.getPassword(), request.getName());
        if (request.getRole() != null && !request.getRole().trim().isEmpty()) {
            applyRole(user, request.getRole().trim());
        }
        userRepository.save(user);
        return toResponse(user);
    }

    private void applyRole(UserEntity user, String roleName) {
        Asserts.isTrue(!"ADMIN".equals(roleName), MockxErrorCodeEnum.ADMIN_ROLE_ASSIGN_FORBIDDEN);
        RoleEntity role = Asserts.notNull(roleRepository.findByName(roleName).orElse(null),
                MockxErrorCodeEnum.ROLE_NOT_FOUND);
        user.setRole(role.getName());
    }

    @Transactional
    public ListUserRow update(Long id, UpdateUserRequest request) {
        UserEntity user = getByIdOrThrow(id);
        user.setName(request.getName());
        if (request.getRole() != null && !request.getRole().trim().isEmpty()) {
            Asserts.isTrue(!"ADMIN".equals(user.getRole()), MockxErrorCodeEnum.ADMIN_ACCOUNT_LOCKED);
            applyRole(user, request.getRole().trim());
        }
        userRepository.save(user);
        return toResponse(user);
    }

    @Transactional
    public void resetPassword(Long id, String newPassword) {
        UserEntity user = getByIdOrThrow(id);
        Asserts.isTrue(!"ADMIN".equals(user.getRole()), MockxErrorCodeEnum.ADMIN_PASSWORD_RESET_FORBIDDEN);
        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);
    }

    @Transactional
    public ListUserRow setStatus(Long id, boolean enabled) {
        UserEntity user = getByIdOrThrow(id);
        Asserts.isTrue(!"ADMIN".equals(user.getRole()), MockxErrorCodeEnum.ADMIN_CANNOT_DISABLE);
        user.setStatus(enabled ? UserStatus.ENABLED : UserStatus.DISABLED);
        userRepository.save(user);
        if (!enabled) {
            afterCommit(() -> serverManager.stopAllOfUser(id));
        }
        return toResponse(user);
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
    public Page<ListUserRow> page(long page, long size, UserStatus status) {
        return page(page, size, status, null);
    }

    public Page<ListUserRow> page(long page, long size, UserStatus status, String keyword) {
        Pageable pageable = PageUtils.of(page, size, Sort.by(Sort.Direction.DESC, "id"));
        UserStatus statusFilter = status;
        String keywordFilter = StringUtils.trimToNull(keyword);
        var result = keywordFilter != null
                ? userRepository.search(statusFilter, keywordFilter, pageable)
                : statusFilter == null
                        ? userRepository.findAll(pageable)
                        : userRepository.findByStatus(statusFilter, pageable);
        List<ListUserRow> views = result.getContent().stream().map(this::toResponse).collect(Collectors.toList());
        return new Page<>(views, result.getTotalElements());
    }

    private void ensureUsernameAvailable(String username) {
        Asserts.isTrue(userRepository.countByUsername(username) == 0, MockxErrorCodeEnum.USERNAME_EXISTS);
    }

    public ListUserRow toResponse(UserEntity user) {
        return new ListUserRow(user.getId(), user.getUsername(), user.getName(),
                user.getRole(), user.getStatus().name(), user.getCreatedAt(), null);
    }
}
