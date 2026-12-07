package io.mockx.service.exception;

import io.mockx.common.error.ErrorCode;
import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum MockPlanErrorCodeEnum implements ErrorCode {
    MOCK_PLAN_NOT_FOUND(HttpStatus.NOT_FOUND, 114001),
    MOCK_PLAN_EMPTY(HttpStatus.BAD_REQUEST, 114002),
    MOCK_PLAN_ENDPOINT_INVALID(HttpStatus.BAD_REQUEST, 114003),
    MOCK_PLAN_SCENE_INVALID(HttpStatus.BAD_REQUEST, 114004),
    MOCK_PLAN_ARGUMENTS_INVALID(HttpStatus.BAD_REQUEST, 114005),
    MOCK_PLAN_HTTP_ONLY(HttpStatus.BAD_REQUEST, 114006);

    private final HttpStatus status;
    private final int code;

    MockPlanErrorCodeEnum(HttpStatus status, int code) {
        this.status = status;
        this.code = code;
    }
}
