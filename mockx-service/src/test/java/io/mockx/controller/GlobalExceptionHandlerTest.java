package io.mockx.controller;

import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import io.mockx.common.web.ApiResponse;
import io.mockx.common.web.GlobalExceptionHandler;
import io.mockx.common.web.UnreadableBodyCodeResolver;
import io.mockx.enums.Protocol;
import io.mockx.exception.MockxErrorCodeEnum;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 请求体不可读映射：协议枚举绑定失败（白名单外协议，含已移除的 MQTT）经业务裁决端口
 * 显式映射 PROTOCOL_NOT_SUPPORTED；无裁决（或裁决不出）回落 COMMON_PARAM_INVALID。
 */
class GlobalExceptionHandlerTest {

    @Test
    void protocolBindingFailureMapsToProtocolNotSupported() {
        InvalidFormatException cause = new InvalidFormatException(null, "MQTT", "MQTT", Protocol.class);
        GlobalExceptionHandler handler = handlerWith(List.of(
                ex -> ex.getCause() instanceof InvalidFormatException
                        && ((InvalidFormatException) ex.getCause()).getTargetType() == Protocol.class
                        ? MockxErrorCodeEnum.PROTOCOL_NOT_SUPPORTED : null));

        ResponseEntity<ApiResponse<Void>> response = handler.handleUnreadableMessage(
                new HttpMessageNotReadableException("JSON parse error", cause, null));
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals(MockxErrorCodeEnum.PROTOCOL_NOT_SUPPORTED.code(), response.getBody().getCode());
    }

    @Test
    void otherBindingFailuresFallBackToParamInvalid() {
        InvalidFormatException cause = new InvalidFormatException(null, "x", "x", Integer.class);
        GlobalExceptionHandler handler = handlerWith(List.of());

        ResponseEntity<ApiResponse<Void>> response = handler.handleUnreadableMessage(
                new HttpMessageNotReadableException("JSON parse error", cause, null));
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals("COMMON_PARAM_INVALID", response.getBody().getCode());
    }

    @Test
    void serviceExceptionRendersLocaleMessageFromKey() {
        StaticMessageSource messageSource = new StaticMessageSource();
        messageSource.addMessage("error.WORKSPACE_REQUIRED", java.util.Locale.SIMPLIFIED_CHINESE, "缺少 Workspace 上下文");
        GlobalExceptionHandler handler = handlerWith(messageSource, List.of());

        ResponseEntity<ApiResponse<Void>> response = handler.handleService(
                new io.mockx.common.error.ServiceException(MockxErrorCodeEnum.WORKSPACE_REQUIRED));
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals("WORKSPACE_REQUIRED", response.getBody().getCode());
        assertEquals("缺少 Workspace 上下文", response.getBody().getMessage());
    }

    private GlobalExceptionHandler handlerWith(List<UnreadableBodyCodeResolver> resolvers) {
        return handlerWith(new StaticMessageSource(), resolvers);
    }

    private GlobalExceptionHandler handlerWith(StaticMessageSource messageSource,
                                               List<UnreadableBodyCodeResolver> resolvers) {
        @SuppressWarnings("unchecked")
        org.springframework.beans.factory.ObjectProvider<UnreadableBodyCodeResolver> provider =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.iterator()).thenReturn(resolvers.iterator());
        return new GlobalExceptionHandler(messageSource, provider);
    }
}
