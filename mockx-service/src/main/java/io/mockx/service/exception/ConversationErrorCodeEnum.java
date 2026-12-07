package io.mockx.service.exception;

import io.mockx.common.error.ErrorCode;
import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum ConversationErrorCodeEnum implements ErrorCode {
    CONVERSATION_NOT_FOUND(HttpStatus.NOT_FOUND, 105001),
    CONVERSATION_ARCHIVED(HttpStatus.CONFLICT, 105002),
    CONVERSATION_FORBIDDEN(HttpStatus.FORBIDDEN, 105003),
    CONVERSATION_SERVER_NOT_FOUND(HttpStatus.NOT_FOUND, 105004);

    private final HttpStatus status;
    private final int code;

    ConversationErrorCodeEnum(HttpStatus status, int code) {
        this.status = status;
        this.code = code;
    }
}
