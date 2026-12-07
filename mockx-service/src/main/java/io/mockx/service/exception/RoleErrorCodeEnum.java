package io.mockx.service.exception;

import io.mockx.common.error.ErrorCode;
import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum RoleErrorCodeEnum implements ErrorCode {
    ROLE_NOT_FOUND(HttpStatus.NOT_FOUND, 110001),
    ROLE_NAME_EXISTS(HttpStatus.CONFLICT, 110002),
    ROLE_IN_USE(HttpStatus.CONFLICT, 110003),
    ROLE_SYSTEM_LOCKED(HttpStatus.FORBIDDEN, 110004),
    ROLE_PERMISSIONS_LOCKED(HttpStatus.FORBIDDEN, 110005),
    INVALID_PERMISSION_CODE(HttpStatus.BAD_REQUEST, 110006);

    private final HttpStatus status;
    private final int code;

    RoleErrorCodeEnum(HttpStatus status, int code) {
        this.status = status;
        this.code = code;
    }
}
