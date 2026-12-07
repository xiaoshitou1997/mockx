package io.mockx.service.exception;

import io.mockx.common.error.ErrorCode;
import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum WorkspaceErrorCodeEnum implements ErrorCode {
    WORKSPACE_REQUIRED(HttpStatus.BAD_REQUEST, 101001),
    WORKSPACE_NOT_FOUND(HttpStatus.NOT_FOUND, 101002),
    WORKSPACE_FORBIDDEN(HttpStatus.FORBIDDEN, 101003),
    WORKSPACE_MEMBER_NOT_FOUND(HttpStatus.NOT_FOUND, 101004),
    CANNOT_REMOVE_OWNER(HttpStatus.CONFLICT, 101005),
    CANNOT_TRANSFER_TO_SELF(HttpStatus.CONFLICT, 101006);

    private final HttpStatus status;
    private final int code;

    WorkspaceErrorCodeEnum(HttpStatus status, int code) {
        this.status = status;
        this.code = code;
    }
}
