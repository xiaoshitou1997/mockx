package io.mockx.service.exception;

import io.mockx.common.error.ErrorCode;
import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum ApiKeyErrorCodeEnum implements ErrorCode {
    API_KEY_NOT_FOUND(HttpStatus.NOT_FOUND, 118001),
    API_KEY_FORBIDDEN(HttpStatus.FORBIDDEN, 118002);

    private final HttpStatus status;
    private final int code;

    ApiKeyErrorCodeEnum(HttpStatus status, int code) {
        this.status = status;
        this.code = code;
    }
}
