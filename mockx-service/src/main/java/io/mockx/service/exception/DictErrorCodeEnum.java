package io.mockx.service.exception;

import io.mockx.common.error.ErrorCode;
import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum DictErrorCodeEnum implements ErrorCode {
    DICT_NOT_FOUND(HttpStatus.NOT_FOUND, 120001);

    private final HttpStatus status;
    private final int code;

    DictErrorCodeEnum(HttpStatus status, int code) {
        this.status = status;
        this.code = code;
    }
}
