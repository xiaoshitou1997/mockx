package io.mockx.service.service;

import io.mockx.common.error.ServiceException;
import io.mockx.service.response.apikey.CreateApiKeyResponse;
import io.mockx.service.entity.ApiKeyEntity;
import io.mockx.service.repository.ApiKeyRepository;
import io.mockx.service.security.UserPrincipal;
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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import io.mockx.service.exception.ApiKeyErrorCodeEnum;
import io.mockx.service.service.ApiKeyService;

@ExtendWith(MockitoExtension.class)
class ApiKeyServiceTest {

    @Mock ApiKeyRepository apiKeyRepository;

    private ApiKeyService service() {
        org.springframework.context.support.ResourceBundleMessageSource messageSource =
                new org.springframework.context.support.ResourceBundleMessageSource();
        messageSource.setBasename("messages");
        messageSource.setDefaultEncoding("UTF-8");
        messageSource.setFallbackToSystemLocale(false);
        return new ApiKeyService(apiKeyRepository, messageSource);
    }

    @BeforeEach
    void authenticate() {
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

        CreateApiKeyResponse view = service().create("ci");

        assertThat(view.getKey().startsWith("mk_")).isTrue();
        ArgumentCaptor<ApiKeyEntity> captor = ArgumentCaptor.forClass(ApiKeyEntity.class);
        verify(apiKeyRepository).save(captor.capture());
        ApiKeyEntity saved = captor.getValue();
        assertThat(saved.getKeyHash()).isNotEqualTo(view.getKey());
        assertThat(saved.getKeyHash().length()).as("SHA-256 hex length").isEqualTo(64);
        assertThat(saved.getKeyPrefix()).isEqualTo(view.getKey().substring(0, 8));
        assertThat(saved.getUserId()).isEqualTo(21L);
        assertThat(saved.getActive()).isTrue();
    }

    @Test
    void pageOnlyReturnsCurrentUserKeys() {
        when(apiKeyRepository.findByUserIdOrderByIdDesc(org.mockito.ArgumentMatchers.eq(21L), any()))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(Collections.singletonList(key(1L, 21L, true))));

        assertThat(service().page(0, 20).getItems().size()).isEqualTo(1);
        verify(apiKeyRepository).findByUserIdOrderByIdDesc(org.mockito.ArgumentMatchers.eq(21L), any());
    }

    @Test
    void revokeRejectsMissingKey() {
        when(apiKeyRepository.findById(99L)).thenReturn(Optional.empty());

        ServiceException ex = catchThrowableOfType(() -> service().revoke(99L), ServiceException.class);
        assertThat(ex).isNotNull();

        assertThat(ex.getErrorCode()).isEqualTo(ApiKeyErrorCodeEnum.API_KEY_NOT_FOUND);
    }

    @Test
    void revokeRejectsForeignKey() {
        when(apiKeyRepository.findById(9L)).thenReturn(Optional.of(key(9L, 33L, true)));

        ServiceException ex = catchThrowableOfType(() -> service().revoke(9L), ServiceException.class);
        assertThat(ex).isNotNull();

        assertThat(ex.getErrorCode()).isEqualTo(ApiKeyErrorCodeEnum.API_KEY_FORBIDDEN);
        verify(apiKeyRepository, never()).save(any());
    }

    @Test
    void revokeDeactivatesOwnKey() {
        ApiKeyEntity own = key(9L, 21L, true);
        when(apiKeyRepository.findById(9L)).thenReturn(Optional.of(own));
        when(apiKeyRepository.save(any(ApiKeyEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service().revoke(9L);

        assertThat(own.getActive()).isFalse();
    }
}
