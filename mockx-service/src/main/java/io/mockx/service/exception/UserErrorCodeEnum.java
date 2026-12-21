package io.mockx.service.exception;

import io.mockx.common.error.ErrorCode;
import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum UserErrorCodeEnum implements ErrorCode {
    USER_NOT_FOUND(HttpStatus.NOT_FOUND, 109001),
    USERNAME_EXISTS(HttpStatus.CONFLICT, 109002),
    USER_INVALID_ROLE(HttpStatus.BAD_REQUEST, 109003),
    USER_ROLE_SELF_CHANGE_FORBIDDEN(HttpStatus.FORBIDDEN, 109004),
    USER_LAST_SUPER_PROTECTED(HttpStatus.CONFLICT, 109005),
    USER_REGISTRATION_DISABLED(HttpStatus.FORBIDDEN, 109006);

    private final HttpStatus status;
    private final int code;

    UserErrorCodeEnum(HttpStatus status, int code) {
        this.status = status;
        this.code = code;
    }
}
