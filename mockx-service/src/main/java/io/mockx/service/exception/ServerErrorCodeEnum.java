package io.mockx.service.exception;

import io.mockx.common.error.ErrorCode;
import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum ServerErrorCodeEnum implements ErrorCode {
    SERVER_NOT_FOUND(HttpStatus.NOT_FOUND, 102001),
    SERVER_NAME_EXISTS(HttpStatus.CONFLICT, 102002),
    SERVER_START_FAILED(HttpStatus.INTERNAL_SERVER_ERROR, 102003),
    SERVER_NOT_RUNNING(HttpStatus.CONFLICT, 102004),
    SERVER_PORT_BIND_FAILED(HttpStatus.CONFLICT, 102005),
    PORT_IN_USE(HttpStatus.CONFLICT, 102006),
    SERVER_FORBIDDEN(HttpStatus.FORBIDDEN, 102007),
    TLS_REQUIRES_CERT(HttpStatus.BAD_REQUEST, 102008),
    TLS_CERT_INVALID(HttpStatus.BAD_REQUEST, 102009),
    PROTOCOL_NOT_SUPPORTED(HttpStatus.BAD_REQUEST, 102010),
    IMPORT_CONFIG_INVALID(HttpStatus.BAD_REQUEST, 102011),
    MANAGEMENT_PANELS_INVALID(HttpStatus.INTERNAL_SERVER_ERROR, 102012);

    private final HttpStatus status;
    private final int code;

    ServerErrorCodeEnum(HttpStatus status, int code) {
        this.status = status;
        this.code = code;
    }
}
