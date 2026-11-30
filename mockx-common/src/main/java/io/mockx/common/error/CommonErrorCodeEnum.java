package io.mockx.common.error;

import org.springframework.http.HttpStatus;

public enum CommonErrorCodeEnum implements ErrorCode {

    COMMON_INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR),

    COMMON_PARAM_INVALID(HttpStatus.BAD_REQUEST),

    COMMON_UNAUTHORIZED(HttpStatus.UNAUTHORIZED),

    COMMON_SESSION_EXPIRED(HttpStatus.UNAUTHORIZED),

    COMMON_LOGIN_FAILED(HttpStatus.UNAUTHORIZED),

    COMMON_FORBIDDEN(HttpStatus.FORBIDDEN),

    COMMON_NOT_FOUND(HttpStatus.NOT_FOUND);

    private final HttpStatus status;

    CommonErrorCodeEnum(HttpStatus status) {
        this.status = status;
    }

    @Override
    public HttpStatus status() {
        return status;
    }

    @Override
    public String code() {
        return name();
    }
}
