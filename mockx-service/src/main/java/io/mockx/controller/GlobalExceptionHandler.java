package io.mockx.controller;

import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import io.mockx.ApiResponse;
import io.mockx.enums.Protocol;
import io.mockx.exception.BizException;
import io.mockx.exception.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.text.MessageFormat;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private final MessageSource messageSource;

    public GlobalExceptionHandler(MessageSource messageSource) {
        this.messageSource = messageSource;
    }

    @ExceptionHandler(BizException.class)
    public ResponseEntity<ApiResponse<Void>> handleBiz(BizException ex) {
        ErrorCode code = ex.getErrorCode();
        String message;
        if (ex.hasCustomMessage()) {
            message = ex.getMessage();
        } else {
            String pattern = messageSource.getMessage("error." + code.name(), null, code.getDefaultMessage(), LocaleContextHolder.getLocale());
            if (ex.getMessageArgs() != null && ex.getMessageArgs().length > 0) {
                message = MessageFormat.format(pattern, ex.getMessageArgs());
            } else {
                message = pattern;
            }
        }
        return ResponseEntity.status(code.getHttpStatus())
                .body(ApiResponse.error(code.getCode(), message));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleValidation(MethodArgumentNotValidException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(error -> messageSource.getMessage(error, LocaleContextHolder.getLocale()))
                .orElse(errorMessage(ErrorCode.BAD_REQUEST));
        return ResponseEntity.status(ErrorCode.BAD_REQUEST.getHttpStatus())
                .body(ApiResponse.error(ErrorCode.BAD_REQUEST.getCode(), message));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> handleUnreadableMessage(HttpMessageNotReadableException ex) {
        ErrorCode code = ErrorCode.BAD_REQUEST;
        // 协议字段绑定失败（白名单外协议，含已移除的 MQTT）显式映射协议错误码，与 import 路径一致
        if (ex.getCause() instanceof InvalidFormatException
                && ((InvalidFormatException) ex.getCause()).getTargetType() == Protocol.class) {
            code = ErrorCode.PROTOCOL_NOT_SUPPORTED;
        }
        return ResponseEntity.status(code.getHttpStatus())
                .body(ApiResponse.error(code.getCode(), errorMessage(code)));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        ErrorCode code = ErrorCode.BAD_REQUEST;
        return ResponseEntity.status(code.getHttpStatus())
                .body(ApiResponse.error(code.getCode(), errorMessage(code)));
    }

    /** 缺失 multipart part（如附件上传缺 file）属客户端错误，返回 400 而非落入 500。 */
    @ExceptionHandler({MissingServletRequestPartException.class, MultipartException.class})
    public ResponseEntity<ApiResponse<Void>> handleMissingPart(Exception ex) {
        ErrorCode code = ErrorCode.BAD_REQUEST;
        return ResponseEntity.status(code.getHttpStatus())
                .body(ApiResponse.error(code.getCode(), errorMessage(code)));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<Void>> handleAccessDenied(AccessDeniedException ex) {
        ErrorCode code = ErrorCode.FORBIDDEN;
        return ResponseEntity.status(code.getHttpStatus())
                .body(ApiResponse.error(code.getCode(), errorMessage(code)));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleOther(Exception ex) {
        log.error("Unhandled exception", ex);
        ErrorCode code = ErrorCode.INTERNAL_ERROR;
        return ResponseEntity.status(code.getHttpStatus())
                .body(ApiResponse.error(code.getCode(), errorMessage(code)));
    }

    private String errorMessage(ErrorCode code) {
        return messageSource.getMessage("error." + code.name(), null, code.getDefaultMessage(), LocaleContextHolder.getLocale());
    }
}
