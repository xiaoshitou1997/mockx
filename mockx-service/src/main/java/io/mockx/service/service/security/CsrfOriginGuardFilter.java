package io.mockx.service.service.security;

import io.mockx.common.error.CommonErrorCodeEnum;
import io.mockx.common.web.RestAuthenticationEntryPoint;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.MessageSourceAccessor;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.support.RequestContextUtils;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;

@Component
public class CsrfOriginGuardFilter extends OncePerRequestFilter {

    private final MessageSourceAccessor messageSourceAccessor;
    private final JsonMapper jsonMapper;

    public CsrfOriginGuardFilter(MessageSourceAccessor messageSourceAccessor, JsonMapper jsonMapper) {
        this.messageSourceAccessor = messageSourceAccessor;
        this.jsonMapper = jsonMapper;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        if (isUnsafeMethod(request.getMethod())) {
            String origin = request.getHeader("Origin");
            if (origin != null && !origin.isBlank() && !isSameOrigin(origin, request)) {
                LocaleContextHolder.setLocale(RequestContextUtils.getLocale(request));
                try {
                    RestAuthenticationEntryPoint.render(response, CommonErrorCodeEnum.COMMON_FORBIDDEN,
                            messageSourceAccessor, jsonMapper);
                } finally {
                    LocaleContextHolder.resetLocaleContext();
                }
                return;
            }
        }
        chain.doFilter(request, response);
    }

    private boolean isUnsafeMethod(String method) {
        return "POST".equals(method) || "PUT".equals(method)
                || "DELETE".equals(method) || "PATCH".equals(method);
    }

    private boolean isSameOrigin(String origin, HttpServletRequest request) {
        try {
            URI originUri = URI.create(origin);
            URI hostUri = URI.create("http://" + request.getHeader("Host"));
            String originHost = originUri.getHost();
            String hostPart = hostUri.getHost();
            if (originHost == null || hostPart == null || !originHost.equals(hostPart)) {
                return false;
            }
            int originPort = originUri.getPort();
            int hostPort = hostUri.getPort();
            return originPort < 0 || hostPort < 0 || originPort == hostPort;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
