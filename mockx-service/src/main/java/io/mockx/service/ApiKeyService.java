package io.mockx.service;

import io.mockx.dto.apikey.ApiKeyCreatedView;
import io.mockx.dto.apikey.ApiKeyView;
import io.mockx.entity.ApiKeyEntity;
import io.mockx.common.error.ServiceException;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.repository.ApiKeyRepository;
import io.mockx.security.SecurityUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class ApiKeyService {

    private final ApiKeyRepository apiKeyRepository;
    private final SecureRandom random = new SecureRandom();
    private final org.springframework.context.MessageSource messageSource;

    /** Compat ctor: without MessageSource the caller gets the raw message key. */
    public ApiKeyService(ApiKeyRepository apiKeyRepository) {
        this(apiKeyRepository, null);
    }

    @Autowired
    public ApiKeyService(ApiKeyRepository apiKeyRepository,
                         org.springframework.context.MessageSource messageSource) {
        this.apiKeyRepository = apiKeyRepository;
        this.messageSource = messageSource;
    }

    @Transactional
    public ApiKeyCreatedView create(String name) {
        Long userId = SecurityUtils.currentUserId();
        byte[] rawBytes = new byte[32];
        random.nextBytes(rawBytes);
        String rawKey = "mk_" + Base64.getUrlEncoder().withoutPadding().encodeToString(rawBytes);

        ApiKeyEntity entity = new ApiKeyEntity();
        entity.setUserId(userId);
        entity.setKeyHash(hashKey(rawKey));
        entity.setKeyPrefix(rawKey.substring(0, Math.min(8, rawKey.length())));
        entity.setName(name);
        entity.setActive(true);
        apiKeyRepository.save(entity);

        // 系统生成提示按请求 locale 渲染（不硬编码中文，前端原样展示）
        String message = messageSource == null ? "ui.apikey.created.once"
                : messageSource.getMessage("ui.apikey.created.once", null,
                        org.springframework.context.i18n.LocaleContextHolder.getLocale());
        return new ApiKeyCreatedView(entity.getId(), name, rawKey, message);
    }

    public List<ApiKeyView> list() {
        Long userId = SecurityUtils.currentUserId();
        return apiKeyRepository.findByUserId(userId).stream()
                .map(entity -> new ApiKeyView(entity.getId(), entity.getName(), entity.getKeyPrefix(),
                        entity.getActive(), entity.getCreatedAt()))
                .collect(Collectors.toList());
    }

    @Transactional
    public void revoke(Long id) {
        ApiKeyEntity key = apiKeyRepository.findById(id)
                .orElseThrow(() -> new ServiceException(MockxErrorCodeEnum.API_KEY_NOT_FOUND));
        if (!key.getUserId().equals(SecurityUtils.currentUserId())) {
            throw new ServiceException(MockxErrorCodeEnum.API_KEY_FORBIDDEN);
        }
        key.setActive(false);
        apiKeyRepository.save(key);
    }

    private String hashKey(String key) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(key.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
