package io.mockx.service.service;

import io.mockx.service.response.user.CreateUserResp;
import io.mockx.common.util.PageUtils;
import io.mockx.service.entity.enums.UserStatusEnum;
import io.mockx.common.error.Asserts;
import io.mockx.common.web.PageResp;
import io.mockx.service.request.user.CreateUserReq;
import io.mockx.service.request.user.UpdateUserReq;
import io.mockx.service.response.user.PageUserItem;
import io.mockx.service.entity.UserEntity;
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
import java.util.stream.Collectors;

import io.mockx.service.service.ServerManager;
import io.mockx.service.exception.UserErrorCodeEnum;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final ServerManager serverManager;

    private static final String DEFAULT_ROLE = "USER";

    public UserService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       ServerManager serverManager) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.serverManager = serverManager;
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
    public CreateUserResp create(CreateUserReq request) {
        // R1' 退役：角色由管理员体系管理，业务侧角色固定 USER（入参 role 一律忽略）
        UserEntity user = register(request.getUsername(), request.getPassword(), request.getName());
        userRepository.save(user);
        return new CreateUserResp(user.getId());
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
        // R1' 退役：角色由管理员体系管理，业务侧角色固定 USER（update 不再改 role）
        userRepository.save(user);
    }

    @Transactional
    public void resetPassword(Long id, String newPassword) {
        UserEntity user = getByIdOrThrow(id);
        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);
    }

    /** 管理端配额设置：null 字段保持不变（V22 两表分离，配额列随迁移落地）。 */
    @Transactional
    public void updateQuota(Long id, Long quotaServer, Long quotaEndpoint, Long quotaRps) {
        UserEntity user = getByIdOrThrow(id);
        if (quotaServer != null) {
            user.setQuotaServer(quotaServer);
        }
        if (quotaEndpoint != null) {
            user.setQuotaEndpoint(quotaEndpoint);
        }
        if (quotaRps != null) {
            user.setQuotaRps(quotaRps);
        }
        userRepository.save(user);
    }

    public void enable(Long id) {
        setStatus(id, true);
    }

    public void disable(Long id) {
        setStatus(id, false);
    }
    private UserEntity setStatus(Long id, boolean enabled) {
        UserEntity user = getByIdOrThrow(id);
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
