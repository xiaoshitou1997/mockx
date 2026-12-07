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
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import jakarta.validation.ConstraintViolationException;
import org.springframework.validation.BindException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import java.util.ArrayList;
import java.util.List;

import org.springframework.web.servlet.resource.NoResourceFoundException;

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
    public ResponseEntity<Result<Void>> handleService(ServiceException ex) {
        ErrorCode code = ex.getErrorCode();
        return ResponseEntity.status(code.status()).body(Result.fail(code, ex.getArgs()));
    }

    @ExceptionHandler(BindException.class)
    public ResponseEntity<Result<List<ParamErrorDetail>>> handleValidation(BindException ex) {
        ErrorCode code = CommonErrorCodeEnum.COMMON_PARAM_INVALID;
        List<ParamErrorDetail> details = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> new ParamErrorDetail(error.getField(),
                        messageSource.getMessage(error, LocaleContextHolder.getLocale())))
                .toList();
        return ResponseEntity.status(code.status()).body(Result.failWith(code, details));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Result<Void>> handleUnreadableMessage(HttpMessageNotReadableException ex) {
        for (UnreadableBodyCodeResolver resolver : unreadableBodyResolvers) {
            ErrorCode resolved = resolver.resolve(ex);
            if (resolved != null) {
                return respond(resolved);
            }
        }
        return respond(CommonErrorCodeEnum.COMMON_PARAM_INVALID);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Result<List<ParamErrorDetail>>> handleConstraintViolation(
            ConstraintViolationException ex) {
        ErrorCode code = CommonErrorCodeEnum.COMMON_PARAM_INVALID;
        List<ParamErrorDetail> details = ex.getConstraintViolations().stream()
                .map(violation -> new ParamErrorDetail(
                        violation.getPropertyPath().toString(),
                        violation.getMessage()))
                .toList();
        return ResponseEntity.status(code.status()).body(Result.failWith(code, details));
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<Result<List<ParamErrorDetail>>> handleMethodValidation(
            HandlerMethodValidationException ex) {
        ErrorCode code = CommonErrorCodeEnum.COMMON_PARAM_INVALID;
        List<ParamErrorDetail> details = new ArrayList<>();
        ex.getParameterValidationResults().forEach(result -> {
            String field = result.getMethodParameter().getParameterName();
            result.getResolvableErrors().forEach(error -> details.add(new ParamErrorDetail(
                    field == null ? "parameter" : field,
                    messageSource.getMessage(error, LocaleContextHolder.getLocale()))));
        });
        return ResponseEntity.status(code.status()).body(Result.failWith(code, details));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Result<Void>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return respond(CommonErrorCodeEnum.COMMON_PARAM_INVALID);
    }

    @ExceptionHandler({MissingServletRequestPartException.class, MultipartException.class})
    public ResponseEntity<Result<Void>> handleMissingPart(Exception ex) {
        return respond(CommonErrorCodeEnum.COMMON_PARAM_INVALID);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Result<Void>> handleAccessDenied(AccessDeniedException ex) {
        return respond(CommonErrorCodeEnum.COMMON_FORBIDDEN);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Result<Void>> handleNoResource(NoResourceFoundException ex) {
        return respond(CommonErrorCodeEnum.COMMON_NOT_FOUND);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Result<Void>> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex) {
        return respond(CommonErrorCodeEnum.COMMON_METHOD_NOT_ALLOWED);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<Result<Void>> handleMediaTypeNotSupported(HttpMediaTypeNotSupportedException ex) {
        return respond(CommonErrorCodeEnum.COMMON_UNSUPPORTED_MEDIA_TYPE);
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<Result<Void>> handleOptimisticLocking(ObjectOptimisticLockingFailureException ex) {
        return respond(CommonErrorCodeEnum.COMMON_CONFLICT);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Result<Void>> handleOther(Exception ex) {
        log.error("Unhandled exception", ex);
        return respond(CommonErrorCodeEnum.COMMON_INTERNAL_ERROR);
    }

    private ResponseEntity<Result<Void>> respond(ErrorCode code) {
        return ResponseEntity.status(code.status()).body(Result.fail(code));
    }
}
