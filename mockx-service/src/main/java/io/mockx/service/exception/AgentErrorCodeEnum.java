package io.mockx.service.exception;

import io.mockx.common.error.ErrorCode;
import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum AgentErrorCodeEnum implements ErrorCode {
    AGENT_RUN_NOT_FOUND(HttpStatus.NOT_FOUND, 113001),
    AGENT_RUN_ACTIVE(HttpStatus.CONFLICT, 113002),
    AGENT_RUN_NOT_CANCELLABLE(HttpStatus.CONFLICT, 113003),
    AGENT_LOOP_LIMIT_EXCEEDED(HttpStatus.BAD_GATEWAY, 113004),
    TOOL_ARGUMENTS_INVALID(HttpStatus.BAD_REQUEST, 113005),
    TOOL_NAME_UNKNOWN(HttpStatus.BAD_REQUEST, 113006);

    private final HttpStatus status;
    private final int code;

    AgentErrorCodeEnum(HttpStatus status, int code) {
        this.status = status;
        this.code = code;
    }
}
