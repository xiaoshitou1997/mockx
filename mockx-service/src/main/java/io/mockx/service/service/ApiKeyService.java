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
import java.util.List;
import java.util.stream.Collectors;
import io.mockx.service.exception.ApiKeyErrorCodeEnum;


@Service
public class ApiKeyService {

    private static final String DEFAULT_KEY_NAME = "default";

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
        String keyName = name == null || name.isBlank() ? DEFAULT_KEY_NAME : name.trim();
        Long userId = SecurityUtils.currentUserId();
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
                entity.getActive(), entity.getCreatedAt()));
    }

    @Transactional
    public void revoke(Long id) {
        ApiKeyEntity key = Asserts.notNull(apiKeyRepository.findById(id).orElse(null),
                ApiKeyErrorCodeEnum.API_KEY_NOT_FOUND);
        Asserts.isTrue(key.getUserId().equals(SecurityUtils.currentUserId()),
                ApiKeyErrorCodeEnum.API_KEY_FORBIDDEN);
        key.setActive(false);
        apiKeyRepository.save(key);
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
