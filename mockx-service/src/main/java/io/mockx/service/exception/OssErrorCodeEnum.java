package io.mockx.service.exception;

import io.mockx.common.error.ErrorCode;
import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum OssErrorCodeEnum implements ErrorCode {
    OSS_NOT_CONFIGURED(HttpStatus.SERVICE_UNAVAILABLE, 117001),
    OSS_WRITE_FAILED(HttpStatus.INTERNAL_SERVER_ERROR, 117002),
    OSS_READ_FAILED(HttpStatus.BAD_GATEWAY, 117003);

    private final HttpStatus status;
    private final int code;

    OssErrorCodeEnum(HttpStatus status, int code) {
        this.status = status;
        this.code = code;
    }
}
