package io.mockx.common.web;

import org.springframework.core.MethodParameter;
import org.springframework.core.env.Environment;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

@RestControllerAdvice
public class ResultAdvice implements ResponseBodyAdvice<Object> {

    private static final String ERROR_PATH = "/error";

    private final String managementBasePath;

    public ResultAdvice(Environment environment) {
        this.managementBasePath = environment.getProperty("management.endpoints.web.base-path");
    }

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        return true;
    }

    @Override
    public Object beforeBodyWrite(Object body,
                                  MethodParameter returnType,
                                  MediaType selectedContentType,
                                  Class<? extends HttpMessageConverter<?>> selectedConverterType,
                                  ServerHttpRequest request,
                                  ServerHttpResponse response) {
        if (body instanceof Result<?>) {
            return body;
        }
        if (body instanceof byte[] || body instanceof Resource) {
            return body;
        }
        if (selectedContentType != null && !MediaType.APPLICATION_JSON.isCompatibleWith(selectedContentType)) {
            return body;
        }
        if (isManagementEndpoint(request)) {
            return body;
        }
        if (isFrameworkErrorEndpoint(request)) {
            return body;
        }
        return Result.ok(body);
    }

    private boolean isManagementEndpoint(ServerHttpRequest request) {
        if (managementBasePath == null) {
            return false;
        }
        String path = request.getURI().getPath();
        return path != null && path.startsWith(managementBasePath);
    }

    private boolean isFrameworkErrorEndpoint(ServerHttpRequest request) {
        String path = request.getURI().getPath();
        return ERROR_PATH.equals(path);
    }
}
