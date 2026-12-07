package io.mockx.service.exception;

import io.mockx.common.error.ErrorCode;
import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum SceneErrorCodeEnum implements ErrorCode {
    SCENE_NOT_FOUND(HttpStatus.NOT_FOUND, 104001),
    SCENE_MATCH_CONFLICT(HttpStatus.CONFLICT, 104002),
    SCENE_RESPONSE_INVALID(HttpStatus.BAD_REQUEST, 104003),
    SCHEMA_VIOLATION(HttpStatus.BAD_REQUEST, 104004);

    private final HttpStatus status;
    private final int code;

    SceneErrorCodeEnum(HttpStatus status, int code) {
        this.status = status;
        this.code = code;
    }
}
