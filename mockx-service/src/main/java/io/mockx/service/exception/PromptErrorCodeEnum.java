package io.mockx.service.exception;

import io.mockx.common.error.ErrorCode;
import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum PromptErrorCodeEnum implements ErrorCode {
    PROMPT_NOT_FOUND(HttpStatus.NOT_FOUND, 115001),
    PROMPT_NAME_INVALID(HttpStatus.BAD_REQUEST, 115002);

    private final HttpStatus status;
    private final int code;

    PromptErrorCodeEnum(HttpStatus status, int code) {
        this.status = status;
        this.code = code;
    }
}
