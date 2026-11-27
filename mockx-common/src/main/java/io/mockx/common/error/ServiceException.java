package io.mockx.common.error;

/**
 * 业务失败统一异常（RuntimeException 子类）。
 *
 * <p>构造只接受 {@link ErrorCode} 与占位符 args，args 只装数据值（名称、单号、数量一类）；
 * 不提供裸文案构造——文案在输出时刻按请求 locale 经 {@code messageKey()} 渲染，
 * 异常携带成品文案即绕过国际化。</p>
 */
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

    /** 占位符参数，恒非 null；文案渲染时经 MessageFormat 填入 messageKey 对应模式。 */
    public Object[] getArgs() {
        return args;
    }
}
