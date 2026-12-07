package io.mockx.common.error;

import org.springframework.http.HttpStatus;

public enum CommonErrorCodeEnum implements ErrorCode {

    COMMON_INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR),

    COMMON_PARAM_INVALID(HttpStatus.BAD_REQUEST),

    COMMON_UNAUTHORIZED(HttpStatus.UNAUTHORIZED),

    COMMON_SESSION_EXPIRED(HttpStatus.UNAUTHORIZED),

    COMMON_LOGIN_FAILED(HttpStatus.UNAUTHORIZED),

    COMMON_FORBIDDEN(HttpStatus.FORBIDDEN),

    COMMON_NOT_FOUND(HttpStatus.NOT_FOUND),

    COMMON_METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED),

    COMMON_UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE),

    COMMON_TOO_MANY_REQUESTS(HttpStatus.TOO_MANY_REQUESTS),

    COMMON_SERVICE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE),

    COMMON_CONFLICT(HttpStatus.CONFLICT),

    COMMON_UPSTREAM_INVALID(HttpStatus.BAD_GATEWAY);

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
