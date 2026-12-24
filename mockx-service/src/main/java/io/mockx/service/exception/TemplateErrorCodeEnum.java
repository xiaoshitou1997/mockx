package io.mockx.service.exception;

import io.mockx.common.error.ErrorCode;
import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum TemplateErrorCodeEnum implements ErrorCode {
    TEMPLATE_NOT_FOUND(HttpStatus.NOT_FOUND, 108001),
    TEMPLATE_FORBIDDEN(HttpStatus.FORBIDDEN, 108002),
    SYSTEM_TEMPLATE_CANNOT_DELETE(HttpStatus.CONFLICT, 108003),
    TEMPLATE_IMMUTABLE(HttpStatus.CONFLICT, 108004);

    private final HttpStatus status;
    private final int code;

    TemplateErrorCodeEnum(HttpStatus status, int code) {
        this.status = status;
        this.code = code;
    }
}
