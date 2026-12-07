package io.mockx.service.exception;

import io.mockx.common.error.ErrorCode;
import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum RequestLogErrorCodeEnum implements ErrorCode {
    REQUEST_LOG_NOT_FOUND(HttpStatus.NOT_FOUND, 119001),
    REQUEST_LOG_FORBIDDEN(HttpStatus.FORBIDDEN, 119002),
    ONLY_RECORD_OWN_SERVER(HttpStatus.BAD_REQUEST, 119003),
    NO_RECORDABLE_ROUTE(HttpStatus.BAD_REQUEST, 119004);

    private final HttpStatus status;
    private final int code;

    RequestLogErrorCodeEnum(HttpStatus status, int code) {
        this.status = status;
        this.code = code;
    }
}
