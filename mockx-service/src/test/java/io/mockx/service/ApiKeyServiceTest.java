package io.mockx.service;

import io.mockx.common.error.ServiceException;
import io.mockx.dto.apikey.ApiKeyCreatedView;
import io.mockx.entity.ApiKeyEntity;
import io.mockx.exception.MockxErrorCodeEnum;
import io.mockx.repository.ApiKeyRepository;
import io.mockx.security.UserPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Collections;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * ApiKeyService 单测：密钥一次性明文、哈希落库、归属校验与吊销语义。
 * 认证上下文使用真实 SecurityContextHolder 主体对象（不 mock 静态主体）。
 */
@ExtendWith(MockitoExtension.class)
class ApiKeyServiceTest {

    @Mock ApiKeyRepository apiKeyRepository;

    private ApiKeyService service() {
        return new ApiKeyService(apiKeyRepository);
    }

    @BeforeEach
    void authenticate() {
        // SecurityUtils 依赖 UserPrincipal 主体形态（真实主体对象，不 mock 静态上下文）
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(new UserPrincipal(21L, "owner", null), null));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private ApiKeyEntity key(long id, long userId, boolean active) {
        ApiKeyEntity k = new ApiKeyEntity();
        k.setId(id);
        k.setUserId(userId);
        k.setName("k");
        k.setActive(active);
        return k;
    }

    @Test
    void createReturnsPlaintextKeyOnceAndStoresHash() {
        when(apiKeyRepository.save(any(ApiKeyEntity.class))).thenAnswer(invocation -> {
            ApiKeyEntity saved = invocation.getArgument(0);
            saved.setId(5L);
            return saved;
        });

        ApiKeyCreatedView view = service().create("ci");

        assertTrue(view.getKey().startsWith("mk_"));
        // 落库值必须是哈希而不是明文
        ArgumentCaptor<ApiKeyEntity> captor = ArgumentCaptor.forClass(ApiKeyEntity.class);
        verify(apiKeyRepository).save(captor.capture());
        ApiKeyEntity saved = captor.getValue();
        assertNotEquals(view.getKey(), saved.getKeyHash());
        assertEquals(64, saved.getKeyHash().length(), "SHA-256 hex 长度");
        assertEquals(view.getKey().substring(0, 8), saved.getKeyPrefix());
        assertEquals(21L, saved.getUserId());
        assertTrue(saved.getActive());
    }

    @Test
    void listOnlyReturnsCurrentUserKeys() {
        when(apiKeyRepository.findByUserId(21L)).thenReturn(Collections.singletonList(key(1L, 21L, true)));

        assertEquals(1, service().list().size());
        verify(apiKeyRepository).findByUserId(21L);
    }

    @Test
    void revokeRejectsMissingKey() {
        when(apiKeyRepository.findById(99L)).thenReturn(Optional.empty());

        ServiceException ex = assertThrows(ServiceException.class, () -> service().revoke(99L));

        assertEquals(MockxErrorCodeEnum.API_KEY_NOT_FOUND, ex.getErrorCode());
    }

    @Test
    void revokeRejectsForeignKey() {
        when(apiKeyRepository.findById(9L)).thenReturn(Optional.of(key(9L, 33L, true)));

        ServiceException ex = assertThrows(ServiceException.class, () -> service().revoke(9L));

        assertEquals(MockxErrorCodeEnum.API_KEY_FORBIDDEN, ex.getErrorCode());
        verify(apiKeyRepository, never()).save(any());
    }

    @Test
    void revokeDeactivatesOwnKey() {
        ApiKeyEntity own = key(9L, 21L, true);
        when(apiKeyRepository.findById(9L)).thenReturn(Optional.of(own));
        when(apiKeyRepository.save(any(ApiKeyEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service().revoke(9L);

        assertFalse(own.getActive());
    }
}
