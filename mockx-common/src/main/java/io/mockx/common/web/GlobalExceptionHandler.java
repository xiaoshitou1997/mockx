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

import org.springframework.web.servlet.resource.NoResourceFoundException;
/**
 * Global exception handler: uniformly maps {@link ServiceException} and entry-point validation failures.
 * The HTTP status comes from {@code status()}, the envelope {@code code} from {@code code()},
 * and {@code message} is rendered via {@code messageKey()} through the MessageSource with the request locale, with placeholders filled from the exception's args;
 * uncaught exceptions fall back to {@link CommonErrorCodeEnum#COMMON_INTERNAL_ERROR}, and the response carries no stack trace.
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

    /** Bean Validation entry-point validation failure: field-level details go as a list into the envelope data, messages come from the language resources. */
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
        // Request-body deserialization failures in the business value domain (e.g. protocols outside the whitelist) are mapped to business error codes via the port; with no decision, fall back to the parameter error
        for (UnreadableBodyCodeResolver resolver : unreadableBodyResolvers) {
            ErrorCode resolved = resolver.resolve(ex);
            if (resolved != null) {
                return respond(resolved);
            }
        }
        return respond(CommonErrorCodeEnum.COMMON_PARAM_INVALID);
    }

    /** Method-level parameter constraint failure ({@code @RequestParam} etc. on a {@code @Validated} controller), same envelope as request-body validation. */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<List<ParamErrorDetail>>> handleConstraintViolation(
            ConstraintViolationException ex) {
        ErrorCode code = CommonErrorCodeEnum.COMMON_PARAM_INVALID;
        List<ParamErrorDetail> details = ex.getConstraintViolations().stream()
                .map(violation -> new ParamErrorDetail(
                        violation.getPropertyPath().toString(),
                        // The Validator is wired to the MessageSource, so getMessage() already returns the message rendered per request locale
                        violation.getMessage()))
                .toList();
        return ResponseEntity.status(code.status())
                .body(new ApiResponse<>(code.code(), message(code), details));
    }

    /** Method-level parameter constraint ({@code @RequestParam}/{@code @PathVariable} on a {@code @Validated} controller) failure. */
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

    /** A missing multipart part (e.g. an attachment upload without a file) is a client error; return 400 rather than falling into a 500. */
    @ExceptionHandler({MissingServletRequestPartException.class, MultipartException.class})
    public ResponseEntity<ApiResponse<Void>> handleMissingPart(Exception ex) {
        return respond(CommonErrorCodeEnum.COMMON_PARAM_INVALID);
    }

    /** Entry-point functional authorization failures uniformly map to COMMON_FORBIDDEN; Service-layer resource ownership failures use business error codes and do not pass through here. */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<Void>> handleAccessDenied(AccessDeniedException ex) {
        return respond(CommonErrorCodeEnum.COMMON_FORBIDDEN);
    }

    /** No matching route / missing static resource returns COMMON_NOT_FOUND with 404 semantics, not the uncaught-fallback 500. */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleNoResource(NoResourceFoundException ex) {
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
