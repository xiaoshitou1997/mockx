package io.mockx.config;

import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import io.mockx.common.error.ErrorCode;
import io.mockx.common.web.UnreadableBodyCodeResolver;
import io.mockx.enums.Protocol;
import io.mockx.exception.MockxErrorCodeEnum;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.stereotype.Component;

/**
 * 请求体不可读的业务错误码裁决：协议字段绑定到白名单外取值（含已移除协议）
 * 映射 PROTOCOL_NOT_SUPPORTED，其余由全局异常处理器回落 COMMON_PARAM_INVALID。
 */
@Component
public class ProtocolErrorResolver implements UnreadableBodyCodeResolver {

    @Override
    public ErrorCode resolve(HttpMessageNotReadableException ex) {
        if (ex.getCause() instanceof InvalidFormatException
                && ((InvalidFormatException) ex.getCause()).getTargetType() == Protocol.class) {
            return MockxErrorCodeEnum.PROTOCOL_NOT_SUPPORTED;
        }
        return null;
    }
}
