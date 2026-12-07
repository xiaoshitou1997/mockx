package io.mockx.service.exception;

import io.mockx.common.error.ErrorCode;
import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum MessageErrorCodeEnum implements ErrorCode {
    MESSAGE_NOT_FOUND(HttpStatus.NOT_FOUND, 106001),
    MESSAGE_OR_ATTACHMENT_REQUIRED(HttpStatus.BAD_REQUEST, 106002);

    private final HttpStatus status;
    private final int code;

    MessageErrorCodeEnum(HttpStatus status, int code) {
        this.status = status;
        this.code = code;
    }
}
