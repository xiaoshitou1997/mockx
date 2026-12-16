package io.mockx.service.config;

import tools.jackson.databind.exc.InvalidFormatException;
import io.mockx.common.error.ErrorCode;
import io.mockx.common.web.UnreadableBodyCodeResolver;
import io.mockx.service.entity.enums.ProtocolEnum;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.stereotype.Component;
import io.mockx.service.exception.ServerErrorCodeEnum;


@Component
public class ProtocolErrorResolver implements UnreadableBodyCodeResolver {

    @Override
    public ErrorCode resolve(HttpMessageNotReadableException ex) {
        if (ex.getCause() instanceof InvalidFormatException
                && ((InvalidFormatException) ex.getCause()).getTargetType() == ProtocolEnum.class) {
            return ServerErrorCodeEnum.PROTOCOL_NOT_SUPPORTED;
        }
        return null;
    }
}
