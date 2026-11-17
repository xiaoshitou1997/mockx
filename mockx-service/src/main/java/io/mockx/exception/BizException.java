package io.mockx.exception;

import lombok.Getter;

@Getter
public class BizException extends RuntimeException {

    private final ErrorCode errorCode;
    private final Object[] messageArgs;

    public BizException(ErrorCode errorCode) {
        super(errorCode.getDefaultMessage());
        this.errorCode = errorCode;
        this.messageArgs = null;
    }

    public BizException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
        this.messageArgs = null;
    }

    public BizException(ErrorCode errorCode, Object... messageArgs) {
        super(errorCode.getDefaultMessage());
        this.errorCode = errorCode;
        this.messageArgs = messageArgs;
    }

    public boolean hasCustomMessage() {
        return getMessage() != null && !getMessage().equals(errorCode.getDefaultMessage());
    }

    public static BizException of(ErrorCode code) {
        return new BizException(code);
    }

    public static BizException of(ErrorCode code, String message) {
        return new BizException(code, message);
    }

    public static BizException ofArgs(ErrorCode code, Object... args) {
        return new BizException(code, args);
    }
}
