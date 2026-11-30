package io.mockx.common.web;

import io.mockx.common.error.ErrorCode;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;

@Schema(description = "统一响应包络：code 为契约标识（成功固定 0），message 按请求 locale 渲染，data 为业务载荷，requestId 用于排障定位")
@Data
@NoArgsConstructor(access = lombok.AccessLevel.PRIVATE)
public class Result<T> {

    public static final String SUCCESS_CODE = "0";
    public static final String SUCCESS_MESSAGE = "OK";

    private static volatile MessageSource messageSource;

    @Schema(description = "错误码契约标识，成功为 0，失败为 ErrorCode 枚举常量名", example = "0")
    private String code;
    @Schema(description = "按请求 locale 渲染的提示文案", example = "OK")
    private String message;
    @Schema(description = "业务数据载荷，失败时可为空或携带字段级明细")
    private T data;
    @Schema(description = "请求追踪标识，与响应头 X-Request-Id 一致")
    private String requestId;

    private Result(String code, String message, T data) {
        this.code = code;
        this.message = message;
        this.data = data;
        this.requestId = RequestContext.currentRequestId();
    }

    public static void bindMessageSource(MessageSource source) {
        messageSource = source;
    }

    public static <T> Result<T> ok() {
        return new Result<>(SUCCESS_CODE, SUCCESS_MESSAGE, null);
    }

    public static <T> Result<T> ok(T data) {
        return new Result<>(SUCCESS_CODE, SUCCESS_MESSAGE, data);
    }

    public static <T> Result<T> fail(ErrorCode errorCode, Object... args) {
        return new Result<>(errorCode.code(), render(errorCode, args), null);
    }

    public static <T> Result<T> failWith(ErrorCode errorCode, T data, Object... args) {
        return new Result<>(errorCode.code(), render(errorCode, args), data);
    }

    private static String render(ErrorCode errorCode, Object[] args) {
        if (messageSource == null) {
            throw new IllegalStateException("MessageSource not bound: construct GlobalExceptionHandler or the I18nConfig message source before rendering failures");
        }
        return messageSource.getMessage(errorCode.messageKey(), args, LocaleContextHolder.getLocale());
    }
}
