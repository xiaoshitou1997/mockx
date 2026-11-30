package io.mockx.common.error;

public class ServiceException extends RuntimeException {

    private final ErrorCode errorCode;
    private final Object[] args;

    public ServiceException(ErrorCode errorCode, Object... args) {
        super(errorCode.messageKey());
        this.errorCode = errorCode;
        this.args = args == null ? new Object[0] : args;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public Object[] getArgs() {
        return args;
    }
}
