package io.mockx.security;

import tools.jackson.databind.json.JsonMapper;
import io.mockx.common.error.CommonErrorCodeEnum;
import io.mockx.common.web.Result;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.support.RequestContextUtils;

import java.io.IOException;
import java.net.URI;
import java.util.Locale;

@Component
public class CsrfOriginGuardFilter extends OncePerRequestFilter {

    private final JsonMapper jsonMapper;

    public CsrfOriginGuardFilter(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        if (isUnsafeMethod(request.getMethod())) {
            String origin = request.getHeader("Origin");
            if (origin != null && !origin.isBlank() && !isSameOrigin(origin, request)) {
                CommonErrorCodeEnum code = CommonErrorCodeEnum.COMMON_FORBIDDEN;
                Locale locale = RequestContextUtils.getLocale(request);
                response.setStatus(code.status().value());
                response.setContentType("application/json");
                response.setCharacterEncoding("UTF-8");
                LocaleContextHolder.setLocale(locale);
                try {
                    response.getWriter().write(jsonMapper.writeValueAsString(Result.fail(code)));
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
            String originAuthority = originUri.getHost() == null
                    ? null
                    : originUri.getPort() < 0
                            ? originUri.getHost()
                            : originUri.getHost() + ":" + originUri.getPort();
            String hostHeader = request.getHeader("Host");
            return originAuthority != null && originAuthority.equals(hostHeader);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
