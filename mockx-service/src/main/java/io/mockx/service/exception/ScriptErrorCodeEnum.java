package io.mockx.service.exception;

import io.mockx.common.error.ErrorCode;
import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum ScriptErrorCodeEnum implements ErrorCode {
    SCRIPT_REQUIRES_LANG_CONTENT(HttpStatus.BAD_REQUEST, 116001),
    SCRIPT_LANGUAGE_UNAVAILABLE(HttpStatus.BAD_REQUEST, 116002),
    SCRIPT_EXECUTION_FAILED(HttpStatus.BAD_REQUEST, 116003),
    SCRIPT_EXECUTION_INTERRUPTED(HttpStatus.INTERNAL_SERVER_ERROR, 116004),
    SCRIPT_RESULT_INVALID(HttpStatus.BAD_REQUEST, 116005),
    SCRIPT_EXECUTION_TIMEOUT(HttpStatus.BAD_REQUEST, 116006);

    private final HttpStatus status;
    private final int code;

    ScriptErrorCodeEnum(HttpStatus status, int code) {
        this.status = status;
        this.code = code;
    }
}
