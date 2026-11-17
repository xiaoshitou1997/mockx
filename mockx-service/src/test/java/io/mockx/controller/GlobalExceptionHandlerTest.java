package io.mockx.controller;

import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import io.mockx.ApiResponse;
import io.mockx.enums.Protocol;
import io.mockx.exception.ErrorCode;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 协议枚举绑定失败（白名单外协议，含已移除的 MQTT）须显式映射
 * PROTOCOL_NOT_SUPPORTED，与 import/page 路径错误码一致；其余不可读请求体仍为 BAD_REQUEST。
 */
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler(new StaticMessageSource());

    @Test
    void protocolBindingFailureMapsToProtocolNotSupported() {
        InvalidFormatException cause = new InvalidFormatException(null, "MQTT", "MQTT", Protocol.class);
        ResponseEntity<ApiResponse<Void>> response = handler.handleUnreadableMessage(
                new HttpMessageNotReadableException("JSON parse error", cause, null));
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals(ErrorCode.PROTOCOL_NOT_SUPPORTED.getCode(), response.getBody().getCode());
    }

    @Test
    void otherBindingFailuresRemainBadRequest() {
        InvalidFormatException cause = new InvalidFormatException(null, "x", "x", Integer.class);
        ResponseEntity<ApiResponse<Void>> response = handler.handleUnreadableMessage(
                new HttpMessageNotReadableException("JSON parse error", cause, null));
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals(ErrorCode.BAD_REQUEST.getCode(), response.getBody().getCode());
    }
}
