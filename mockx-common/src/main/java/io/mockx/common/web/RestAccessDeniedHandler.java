package io.mockx.common.web;

import io.mockx.common.error.CommonErrorCodeEnum;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.support.MessageSourceAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;

@Component
public class RestAccessDeniedHandler implements AccessDeniedHandler {

    private final MessageSourceAccessor messageSourceAccessor;
    private final JsonMapper jsonMapper;

    public RestAccessDeniedHandler(MessageSourceAccessor messageSourceAccessor, JsonMapper jsonMapper) {
        this.messageSourceAccessor = messageSourceAccessor;
        this.jsonMapper = jsonMapper;
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
        AccessDeniedException accessDeniedException) throws IOException {
        RestAuthenticationEntryPoint.render(response, CommonErrorCodeEnum.COMMON_FORBIDDEN,
            messageSourceAccessor, jsonMapper);
    }
}
