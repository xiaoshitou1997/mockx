package io.mockx.service.exception;

import io.mockx.common.error.ErrorCode;
import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum UserErrorCodeEnum implements ErrorCode {
    USER_NOT_FOUND(HttpStatus.NOT_FOUND, 109001),
    USERNAME_EXISTS(HttpStatus.CONFLICT, 109002);

    private final HttpStatus status;
    private final int code;

    UserErrorCodeEnum(HttpStatus status, int code) {
        this.status = status;
        this.code = code;
    }
}
