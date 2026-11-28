package io.mockx.common.web;

import io.mockx.common.error.CommonErrorCodeEnum;
import io.mockx.common.error.ErrorCode;
import io.mockx.common.error.ServiceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import jakarta.validation.ConstraintViolationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.List;

/**
 * 全局异常处理器：统一映射 {@link ServiceException} 与入口校验失败。
 * HTTP 状态取 {@code status()}，包络 {@code code} 取 {@code code()}，
 * {@code message} 按 {@code messageKey()} 经 MessageSource 以请求 locale 渲染、占位符取异常携带的 args；
 * 未捕获异常兜底 {@link CommonErrorCodeEnum#COMMON_INTERNAL_ERROR}，响应不带堆栈。
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private final MessageSource messageSource;
    private final ObjectProvider<UnreadableBodyCodeResolver> unreadableBodyResolvers;

    public GlobalExceptionHandler(MessageSource messageSource,
                                  ObjectProvider<UnreadableBodyCodeResolver> unreadableBodyResolvers) {
        this.messageSource = messageSource;
        this.unreadableBodyResolvers = unreadableBodyResolvers;
    }

    @ExceptionHandler(ServiceException.class)
    public ResponseEntity<ApiResponse<Void>> handleService(ServiceException ex) {
        ErrorCode code = ex.getErrorCode();
        String pattern = messageSource.getMessage(code.messageKey(), null, code.code(), LocaleContextHolder.getLocale());
        String message = ex.getArgs().length > 0 ? MessageFormat.format(pattern, ex.getArgs()) : pattern;
        return ResponseEntity.status(code.status())
                .body(ApiResponse.error(code.code(), message));
    }

    /** Bean Validation 入口校验失败：字段级明细以列表放包络 data，提示走语言资源。 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<List<ParamErrorDetail>>> handleValidation(MethodArgumentNotValidException ex) {
        ErrorCode code = CommonErrorCodeEnum.COMMON_PARAM_INVALID;
        List<ParamErrorDetail> details = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> new ParamErrorDetail(error.getField(),
                        messageSource.getMessage(error, LocaleContextHolder.getLocale())))
                .toList();
        return ResponseEntity.status(code.status())
                .body(new ApiResponse<>(code.code(), message(code), details));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> handleUnreadableMessage(HttpMessageNotReadableException ex) {
        // 请求体反序列化落在业务取值域（白名单外协议一类）经端口映射业务错误码；裁决不出回落参数错误
        for (UnreadableBodyCodeResolver resolver : unreadableBodyResolvers) {
            ErrorCode resolved = resolver.resolve(ex);
            if (resolved != null) {
                return respond(resolved);
            }
        }
        return respond(CommonErrorCodeEnum.COMMON_PARAM_INVALID);
    }

    /** 方法级参数约束失败（{@code @Validated} 控制器上的 {@code @RequestParam} 等），与请求体校验同一包络。 */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<List<ParamErrorDetail>>> handleConstraintViolation(
            ConstraintViolationException ex) {
        ErrorCode code = CommonErrorCodeEnum.COMMON_PARAM_INVALID;
        List<ParamErrorDetail> details = ex.getConstraintViolations().stream()
                .map(violation -> new ParamErrorDetail(
                        violation.getPropertyPath().toString(),
                        // Validator 已接入 MessageSource，getMessage() 即按请求 locale 渲染后的提示
                        violation.getMessage()))
                .toList();
        return ResponseEntity.status(code.status())
                .body(new ApiResponse<>(code.code(), message(code), details));
    }

    /** 方法级参数约束（{@code @Validated} 控制器上的 {@code @RequestParam}/{@code @PathVariable}）失败。 */
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ApiResponse<List<ParamErrorDetail>>> handleMethodValidation(
            HandlerMethodValidationException ex) {
        ErrorCode code = CommonErrorCodeEnum.COMMON_PARAM_INVALID;
        List<ParamErrorDetail> details = new ArrayList<>();
        ex.getParameterValidationResults().forEach(result -> {
            String field = result.getMethodParameter().getParameterName();
            result.getResolvableErrors().forEach(error -> details.add(new ParamErrorDetail(
                    field == null ? "parameter" : field,
                    messageSource.getMessage(error, LocaleContextHolder.getLocale()))));
        });
        return ResponseEntity.status(code.status())
                .body(new ApiResponse<>(code.code(), message(code), details));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return respond(CommonErrorCodeEnum.COMMON_PARAM_INVALID);
    }

    /** 缺失 multipart part（如附件上传缺 file）属客户端错误，返回 400 而非落入 500。 */
    @ExceptionHandler({MissingServletRequestPartException.class, MultipartException.class})
    public ResponseEntity<ApiResponse<Void>> handleMissingPart(Exception ex) {
        return respond(CommonErrorCodeEnum.COMMON_PARAM_INVALID);
    }

    /** 入口层功能授权失败统一映射 COMMON_FORBIDDEN；Service 层资源归属失败走业务错误码，不经此处。 */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<Void>> handleAccessDenied(AccessDeniedException ex) {
        return respond(CommonErrorCodeEnum.COMMON_FORBIDDEN);
    }

    /** 无匹配路由/静态资源缺失按 404 语义返回 COMMON_NOT_FOUND，不落入未捕获兜底 500。 */
    @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleNoResource(org.springframework.web.servlet.resource.NoResourceFoundException ex) {
        return respond(CommonErrorCodeEnum.COMMON_NOT_FOUND);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleOther(Exception ex) {
        log.error("Unhandled exception", ex);
        return respond(CommonErrorCodeEnum.COMMON_INTERNAL_ERROR);
    }

    private ResponseEntity<ApiResponse<Void>> respond(ErrorCode code) {
        return ResponseEntity.status(code.status()).body(ApiResponse.error(code.code(), message(code)));
    }

    private String message(ErrorCode code) {
        return messageSource.getMessage(code.messageKey(), null, code.code(), LocaleContextHolder.getLocale());
    }
}
