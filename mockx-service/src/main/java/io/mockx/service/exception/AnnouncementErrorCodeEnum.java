package io.mockx.service.exception;

import io.mockx.common.error.ErrorCode;
import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum AnnouncementErrorCodeEnum implements ErrorCode {
    ANNOUNCEMENT_NOT_FOUND(HttpStatus.NOT_FOUND, 121001);

    private final HttpStatus status;
    private final int code;

    AnnouncementErrorCodeEnum(HttpStatus status, int code) {
        this.status = status;
        this.code = code;
    }
}
