package io.mockx.common.error;

import org.springframework.http.HttpStatus;

/**
 * 无业务归属错误码（统一包络与错误码契约的公共骨架）：
 * 未认证、会话过期、登录失败、入口授权失败、入口校验失败与未捕获兜底。
 * 文案键 {@code error.<code>} 随各可运行服务模块的 messages*.properties 维护。
 */
public enum CommonErrorCodeEnum implements ErrorCode {

    /** 未捕获异常兜底（HTTP 500，响应不带堆栈）。 */
    COMMON_INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR),

    /** 入口校验失败（HTTP 400，字段级明细以列表放包络 data）。 */
    COMMON_PARAM_INVALID(HttpStatus.BAD_REQUEST),

    /** 未认证：无会话/令牌、令牌无效或伪造（HTTP 401）。 */
    COMMON_UNAUTHORIZED(HttpStatus.UNAUTHORIZED),

    /** 会话/令牌过期（HTTP 401，前端据此引导重新认证）。 */
    COMMON_SESSION_EXPIRED(HttpStatus.UNAUTHORIZED),

    /** 登录失败，不区分「用户不存在」与「密码错误」（HTTP 401，防账号枚举）。 */
    COMMON_LOGIN_FAILED(HttpStatus.UNAUTHORIZED),

    /** 入口层功能授权失败（HTTP 403，AccessDeniedException 一类）。 */
    COMMON_FORBIDDEN(HttpStatus.FORBIDDEN),

    /** 无匹配路由 / 资源路径不存在（HTTP 404，未匹配 API 路由兜底，语义 404 而非 500）。 */
    COMMON_NOT_FOUND(HttpStatus.NOT_FOUND);

    private final HttpStatus status;

    CommonErrorCodeEnum(HttpStatus status) {
        this.status = status;
    }

    @Override
    public HttpStatus status() {
        return status;
    }

    /** code 等于枚举常量名。 */
    @Override
    public String code() {
        return name();
    }
}
