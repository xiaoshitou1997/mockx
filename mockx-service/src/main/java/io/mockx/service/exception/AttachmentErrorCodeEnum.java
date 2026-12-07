package io.mockx.service.exception;

import io.mockx.common.error.ErrorCode;
import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum AttachmentErrorCodeEnum implements ErrorCode {
    ATTACHMENT_NOT_FOUND(HttpStatus.NOT_FOUND, 107001),
    ATTACHMENT_FORBIDDEN(HttpStatus.FORBIDDEN, 107002),
    ATTACHMENT_SIZE_LIMIT(HttpStatus.BAD_REQUEST, 107003),
    ATTACHMENT_UNSUPPORTED(HttpStatus.BAD_REQUEST, 107004),
    ATTACHMENT_EMPTY(HttpStatus.BAD_REQUEST, 107005),
    ATTACHMENT_TYPE_UNDETECTABLE(HttpStatus.BAD_REQUEST, 107006),
    ATTACHMENT_PARSE_FAILED(HttpStatus.BAD_REQUEST, 107007),
    ATTACHMENT_UPLOAD_FAILED(HttpStatus.BAD_GATEWAY, 107008),
    ATTACHMENT_TYPE_MISMATCH(HttpStatus.BAD_REQUEST, 107009);

    private final HttpStatus status;
    private final int code;

    AttachmentErrorCodeEnum(HttpStatus status, int code) {
        this.status = status;
        this.code = code;
    }
}
