package io.mockx.service.service;

import io.mockx.service.response.apikey.CreateApiKeyResp;
import io.mockx.service.response.apikey.PageApiKeyItem;
import io.mockx.service.entity.ApiKeyEntity;
import io.mockx.common.error.Asserts;
import io.mockx.common.util.PageUtils;
import io.mockx.common.web.PageResp;
import io.mockx.service.repository.ApiKeyRepository;
import io.mockx.service.service.security.SecurityUtils;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import io.mockx.service.exception.ApiKeyErrorCodeEnum;


@Service
public class ApiKeyService {

    private static final int KEY_ENTROPY_BYTES = 32;

    private static final int KEY_PREFIX_LENGTH = 8;

    private static final String KEY_PREFIX = "mk_";

    private final ApiKeyRepository apiKeyRepository;
    private final SecureRandom random = new SecureRandom();
    private final MessageSource messageSource;

    public ApiKeyService(ApiKeyRepository apiKeyRepository,
                         MessageSource messageSource) {
        this.apiKeyRepository = apiKeyRepository;
        this.messageSource = messageSource;
    }

    @Transactional
    public CreateApiKeyResp create(String name) {
        String keyName = name.trim();
        Long userId = SecurityUtils.currentUserId();
        assertNameFree(userId, keyName, null);
        byte[] rawBytes = new byte[KEY_ENTROPY_BYTES];
        random.nextBytes(rawBytes);
        String rawKey = KEY_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(rawBytes);

        ApiKeyEntity entity = new ApiKeyEntity();
        entity.setUserId(userId);
        entity.setKeyHash(hashKey(rawKey));
        entity.setKeyPrefix(rawKey.substring(0, Math.min(KEY_PREFIX_LENGTH, rawKey.length())));
        entity.setName(keyName);
        entity.setActive(true);
        apiKeyRepository.save(entity);

        String message = messageSource.getMessage("ui.apikey.created.once.hint", null, LocaleContextHolder.getLocale());
        return new CreateApiKeyResp(entity.getId(), keyName, rawKey, message);
    }

    @Transactional(readOnly = true)
    public PageResp<PageApiKeyItem> page(long page, long size) {
        Long userId = SecurityUtils.currentUserId();
        org.springframework.data.domain.Page<ApiKeyEntity> result =
                apiKeyRepository.findByUserIdOrderByIdDesc(userId, PageUtils.of(page, size));
        return PageResp.of(result, entity -> new PageApiKeyItem(entity.getId(), entity.getName(), entity.getKeyPrefix(),
                entity.getActive(), entity.getCreatedAt(), entity.getLastUsedAt()));
    }

    /** 重命名：仅 ACTIVE（终态不可变）；同用户 active 域内唯一（排除自身） */
    @Transactional
    public void rename(Long id, String name) {
        ApiKeyEntity key = ownedKey(id);
        Asserts.isTrue(Boolean.TRUE.equals(key.getActive()), ApiKeyErrorCodeEnum.API_KEY_REVOKED_IMMUTABLE);
        String keyName = name.trim();
        assertNameFree(key.getUserId(), keyName, id);
        key.setName(keyName);
        apiKeyRepository.save(key);
    }

    /** 吊销：软删终态（active=false），密钥立即失效且不可复活 */
    @Transactional
    public void revoke(Long id) {
        ApiKeyEntity key = ownedKey(id);
        key.setActive(false);
        apiKeyRepository.save(key);
    }

    /** 物理删除：仅 REVOKED（active 行先吊销再删，防误删且留审计痕迹） */
    @Transactional
    public void purge(Long id) {
        ApiKeyEntity key = ownedKey(id);
        Asserts.isTrue(!Boolean.TRUE.equals(key.getActive()), ApiKeyErrorCodeEnum.API_KEY_NOT_REVOKED);
        apiKeyRepository.delete(key);
    }

    private ApiKeyEntity ownedKey(Long id) {
        ApiKeyEntity key = Asserts.notNull(apiKeyRepository.findById(id).orElse(null),
                ApiKeyErrorCodeEnum.API_KEY_NOT_FOUND);
        Asserts.isTrue(key.getUserId().equals(SecurityUtils.currentUserId()),
                ApiKeyErrorCodeEnum.API_KEY_FORBIDDEN);
        return key;
    }

    /** 同用户 active 域内名称唯一；业务校验给友好文案，V37 partial 唯一索引兜底并发竞态 */
    private void assertNameFree(Long userId, String name, Long excludeId) {
        boolean exists = excludeId == null
                ? apiKeyRepository.existsByUserIdAndActiveTrueAndName(userId, name)
                : apiKeyRepository.existsByUserIdAndActiveTrueAndNameAndIdNot(userId, name, excludeId);
        Asserts.isTrue(!exists, ApiKeyErrorCodeEnum.API_KEY_NAME_DUPLICATE);
    }

    private String hashKey(String key) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(key.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
