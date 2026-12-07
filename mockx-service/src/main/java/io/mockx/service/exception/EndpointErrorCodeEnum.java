package io.mockx.service.exception;

import io.mockx.common.error.ErrorCode;
import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum EndpointErrorCodeEnum implements ErrorCode {
    ENDPOINT_NOT_FOUND(HttpStatus.NOT_FOUND, 103001),
    ENDPOINT_FORBIDDEN(HttpStatus.FORBIDDEN, 103002),
    ENDPOINT_NOT_BELONG_TO_SERVER(HttpStatus.BAD_REQUEST, 103003),
    NEED_SERVER_OR_ENDPOINT(HttpStatus.BAD_REQUEST, 103004),
    ROUTE_CONFLICT(HttpStatus.CONFLICT, 103005),
    RESPONSE_MODE_INVALID(HttpStatus.BAD_REQUEST, 103006);

    private final HttpStatus status;
    private final int code;

    EndpointErrorCodeEnum(HttpStatus status, int code) {
        this.status = status;
        this.code = code;
    }
}
