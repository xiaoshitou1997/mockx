package io.mockx.service.exception;

import io.mockx.common.error.ErrorCode;
import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum LlmErrorCodeEnum implements ErrorCode {
    LLM_API_KEY_MISSING(HttpStatus.BAD_REQUEST, 112001),
    LLM_NO_CHAT_CONTENT(HttpStatus.BAD_REQUEST, 112002),
    LLM_NO_VISION(HttpStatus.BAD_REQUEST, 112003),
    LLM_UPSTREAM_RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, 112004),
    LLM_UPSTREAM_UNAVAILABLE(HttpStatus.BAD_GATEWAY, 112005),
    LLM_UPSTREAM_TIMEOUT(HttpStatus.GATEWAY_TIMEOUT, 112006),
    LLM_UPSTREAM_AUTH_FAILED(HttpStatus.BAD_GATEWAY, 112007),
    LLM_INVALID_RESPONSE(HttpStatus.BAD_GATEWAY, 112008),
    LLM_IMAGE_PAYLOAD_INVALID(HttpStatus.BAD_REQUEST, 112009);

    private final HttpStatus status;
    private final int code;

    LlmErrorCodeEnum(HttpStatus status, int code) {
        this.status = status;
        this.code = code;
    }
}
