package io.mockx.common.web;

import io.mockx.common.error.CommonErrorCodeEnum;
import io.mockx.common.error.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.MessageSourceAccessor;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.support.RequestContextUtils;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Component
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final MessageSourceAccessor messageSourceAccessor;
    private final JsonMapper jsonMapper;

    public RestAuthenticationEntryPoint(MessageSourceAccessor messageSourceAccessor, JsonMapper jsonMapper) {
        this.messageSourceAccessor = messageSourceAccessor;
        this.jsonMapper = jsonMapper;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
        AuthenticationException authException) throws IOException {
        render(response, CommonErrorCodeEnum.COMMON_UNAUTHORIZED, messageSourceAccessor, jsonMapper);
    }

    public static void render(HttpServletResponse response, ErrorCode errorCode,
        MessageSourceAccessor messageSourceAccessor, JsonMapper jsonMapper) throws IOException {
        response.setStatus(errorCode.getStatus().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(jsonMapper.writeValueAsString(Result.fail(errorCode,
            messageSourceAccessor.getMessage(errorCode.getMessage(), (Object[]) null, LocaleContextHolder.getLocale()))));
    }
}
