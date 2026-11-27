package io.mockx.common.web;

import io.mockx.common.error.ErrorCode;
import org.springframework.http.converter.HttpMessageNotReadableException;

/**
 * 请求体不可读异常的业务错误码裁决端口：请求体反序列化失败落在业务取值域
 * （如协议白名单外）时，由可运行服务模块提供实现映射到业务错误码；
 * 无实现或裁决不出时统一回落 {@code COMMON_PARAM_INVALID}。
 */
public interface UnreadableBodyCodeResolver {

    /** 返回业务错误码；无法裁决返回 null。 */
    ErrorCode resolve(HttpMessageNotReadableException ex);
}
