package io.mockx.common.web;

import io.mockx.common.error.CommonErrorCodeEnum;
import io.mockx.common.error.ErrorCode;
import io.mockx.common.error.ServiceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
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
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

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
    public Result<Void> handleServiceException(jakarta.servlet.http.HttpServletResponse response, ServiceException e) {
        return render(response, e.getErrorCode(), e.getArgs());
    }

    @ExceptionHandler(BindException.class)
    public Result<List<ValidationError>> handleValidation(jakarta.servlet.http.HttpServletResponse response,
                                                          BindException e) {
        response.setStatus(CommonErrorCodeEnum.COMMON_PARAM_INVALID.getStatus().value());
        Locale locale = LocaleContextHolder.getLocale();
        List<ValidationError> errors = e.getBindingResult().getFieldErrors().stream()
            .map(fe -> new ValidationError(fe.getField(), messageSource.getMessage(fe, locale)))
            .toList();
        return new Result<>(CommonErrorCodeEnum.COMMON_PARAM_INVALID.getCode(),
            messageSource.getMessage(CommonErrorCodeEnum.COMMON_PARAM_INVALID.getMessage(), null, locale), errors);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public Result<Void> handleUnreadableMessage(jakarta.servlet.http.HttpServletResponse response,
                                                HttpMessageNotReadableException e) {
        for (UnreadableBodyCodeResolver resolver : unreadableBodyResolvers) {
            ErrorCode resolved = resolver.resolve(e);
            if (resolved != null) {
                return render(response, resolved);
            }
        }
        return render(response, CommonErrorCodeEnum.COMMON_PARAM_INVALID);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public Result<List<ValidationError>> handleConstraintViolation(jakarta.servlet.http.HttpServletResponse response,
                                                                   ConstraintViolationException e) {
        response.setStatus(CommonErrorCodeEnum.COMMON_PARAM_INVALID.getStatus().value());
        List<ValidationError> errors = e.getConstraintViolations().stream()
            .map(violation -> new ValidationError(
                violation.getPropertyPath().toString(), violation.getMessage()))
            .toList();
        return new Result<>(CommonErrorCodeEnum.COMMON_PARAM_INVALID.getCode(),
            messageSource.getMessage(CommonErrorCodeEnum.COMMON_PARAM_INVALID.getMessage(), null,
                LocaleContextHolder.getLocale()), errors);
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public Result<List<ValidationError>> handleMethodValidation(jakarta.servlet.http.HttpServletResponse response,
                                                                HandlerMethodValidationException e) {
        response.setStatus(CommonErrorCodeEnum.COMMON_PARAM_INVALID.getStatus().value());
        Locale locale = LocaleContextHolder.getLocale();
        List<ValidationError> errors = new ArrayList<>();
        e.getParameterValidationResults().forEach(result -> {
            String field = result.getMethodParameter().getParameterName();
            result.getResolvableErrors().forEach(error -> errors.add(new ValidationError(
                field == null ? "parameter" : field, messageSource.getMessage(error, locale))));
        });
        return new Result<>(CommonErrorCodeEnum.COMMON_PARAM_INVALID.getCode(),
            messageSource.getMessage(CommonErrorCodeEnum.COMMON_PARAM_INVALID.getMessage(), null, locale), errors);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public Result<Void> handleTypeMismatch(jakarta.servlet.http.HttpServletResponse response,
                                           MethodArgumentTypeMismatchException e) {
        return render(response, CommonErrorCodeEnum.COMMON_PARAM_INVALID);
    }

    @ExceptionHandler({MissingServletRequestPartException.class, MultipartException.class})
    public Result<Void> handleMissingPart(jakarta.servlet.http.HttpServletResponse response, Exception e) {
        return render(response, CommonErrorCodeEnum.COMMON_PARAM_INVALID);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public Result<Void> handleAccessDenied(jakarta.servlet.http.HttpServletResponse response,
                                           AccessDeniedException e) {
        return render(response, CommonErrorCodeEnum.COMMON_FORBIDDEN);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public Result<Void> handleNotFound(jakarta.servlet.http.HttpServletResponse response, NoResourceFoundException e) {
        return render(response, CommonErrorCodeEnum.COMMON_NOT_FOUND);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public Result<Void> handleMethodNotAllowed(jakarta.servlet.http.HttpServletResponse response,
                                               HttpRequestMethodNotSupportedException e) {
        return render(response, CommonErrorCodeEnum.COMMON_METHOD_NOT_ALLOWED);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public Result<Void> handleUnsupportedMediaType(jakarta.servlet.http.HttpServletResponse response,
                                                   HttpMediaTypeNotSupportedException e) {
        return render(response, CommonErrorCodeEnum.COMMON_UNSUPPORTED_MEDIA_TYPE);
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public Result<Void> handleOptimisticLocking(jakarta.servlet.http.HttpServletResponse response,
                                                ObjectOptimisticLockingFailureException e) {
        return render(response, CommonErrorCodeEnum.COMMON_CONFLICT);
    }

    @ExceptionHandler(Exception.class)
    public Result<Void> handleUnexpected(jakarta.servlet.http.HttpServletResponse response, Exception e) {
        log.error("unhandled exception", e);
        return render(response, CommonErrorCodeEnum.COMMON_INTERNAL_ERROR);
    }

    private Result<Void> render(jakarta.servlet.http.HttpServletResponse response, ErrorCode errorCode, Object... args) {
        response.setStatus(errorCode.getStatus().value());
        Locale locale = LocaleContextHolder.getLocale();
        return Result.fail(errorCode, messageSource.getMessage(errorCode.getMessage(), args, locale));
    }
}
