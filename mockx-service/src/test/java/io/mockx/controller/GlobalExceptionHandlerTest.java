package io.mockx.controller;

import tools.jackson.databind.exc.InvalidFormatException;
import io.mockx.common.web.Result;
import io.mockx.common.web.GlobalExceptionHandler;
import io.mockx.common.web.UnreadableBodyCodeResolver;
import io.mockx.enums.Protocol;
import io.mockx.exception.MockxErrorCodeEnum;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    @BeforeEach
    void pinLocale() {
        org.springframework.context.i18n.LocaleContextHolder.setLocale(java.util.Locale.SIMPLIFIED_CHINESE);
    }

    @AfterEach
    void resetLocale() {
        org.springframework.context.i18n.LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void protocolBindingFailureMapsToProtocolNotSupported() {
        InvalidFormatException cause = new InvalidFormatException(null, "MQTT", "MQTT", Protocol.class);
        GlobalExceptionHandler handler = handlerWith(List.of(
                ex -> ex.getCause() instanceof InvalidFormatException
                        && ((InvalidFormatException) ex.getCause()).getTargetType() == Protocol.class
                        ? MockxErrorCodeEnum.PROTOCOL_NOT_SUPPORTED : null));

        ResponseEntity<Result<Void>> response = handler.handleUnreadableMessage(
                new HttpMessageNotReadableException("JSON parse error", cause, null));
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().getCode()).isEqualTo(MockxErrorCodeEnum.PROTOCOL_NOT_SUPPORTED.code());
    }

    @Test
    void otherBindingFailuresFallBackToParamInvalid() {
        InvalidFormatException cause = new InvalidFormatException(null, "x", "x", Integer.class);
        GlobalExceptionHandler handler = handlerWith(List.of());

        ResponseEntity<Result<Void>> response = handler.handleUnreadableMessage(
                new HttpMessageNotReadableException("JSON parse error", cause, null));
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().getCode()).isEqualTo("COMMON_PARAM_INVALID");
    }

    @Test
    void serviceExceptionRendersLocaleMessageFromKey() {
        StaticMessageSource messageSource = new StaticMessageSource();
        messageSource.addMessage("error.WORKSPACE_REQUIRED", java.util.Locale.SIMPLIFIED_CHINESE, "缺少 Workspace 上下文");
        GlobalExceptionHandler handler = handlerWith(messageSource, List.of());
        org.springframework.context.i18n.LocaleContextHolder.setLocale(java.util.Locale.SIMPLIFIED_CHINESE);

        try {
            ResponseEntity<Result<Void>> response = handler.handleService(
                    new io.mockx.common.error.ServiceException(MockxErrorCodeEnum.WORKSPACE_REQUIRED));
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(response.getBody().getCode()).isEqualTo("WORKSPACE_REQUIRED");
            assertThat(response.getBody().getMessage()).isEqualTo("缺少 Workspace 上下文");
        } finally {
            org.springframework.context.i18n.LocaleContextHolder.resetLocaleContext();
        }
    }

    private GlobalExceptionHandler handlerWith(List<UnreadableBodyCodeResolver> resolvers) {
        StaticMessageSource messageSource = new StaticMessageSource();
        for (io.mockx.common.error.CommonErrorCodeEnum code
                : io.mockx.common.error.CommonErrorCodeEnum.values()) {
            messageSource.addMessage(code.messageKey(), java.util.Locale.SIMPLIFIED_CHINESE, code.code());
        }
        for (MockxErrorCodeEnum code : MockxErrorCodeEnum.values()) {
            messageSource.addMessage(code.messageKey(), java.util.Locale.SIMPLIFIED_CHINESE, code.code());
        }
        return handlerWith(messageSource, resolvers);
    }

    private GlobalExceptionHandler handlerWith(StaticMessageSource messageSource,
                                               List<UnreadableBodyCodeResolver> resolvers) {
        Result.bindMessageSource(messageSource);
        @SuppressWarnings("unchecked")
        org.springframework.beans.factory.ObjectProvider<UnreadableBodyCodeResolver> provider =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.iterator()).thenReturn(resolvers.iterator());
        return new GlobalExceptionHandler(messageSource, provider);
    }
}
