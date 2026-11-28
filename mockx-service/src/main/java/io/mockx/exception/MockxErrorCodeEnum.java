package io.mockx.exception;

import io.mockx.common.error.ErrorCode;
import lombok.AllArgsConstructor;
import org.springframework.http.HttpStatus;

/**
 * MockX 业务错误码：一场景一码，{@code code()} 等于枚举常量名，全集唯一
 * （由 ErrorCodesTest 扫描全部错误码枚举校验）；无业务归属的公共码见
 * {@link io.mockx.common.error.CommonErrorCodeEnum}。
 * 文案键按 {@code error.<code>} 派生，在 messages*.properties 双语同批补齐。
 */
@AllArgsConstructor
public enum MockxErrorCodeEnum implements ErrorCode {

    // ── 400 业务参数与状态约束 ──
    WORKSPACE_REQUIRED(HttpStatus.BAD_REQUEST),
    WORKSPACE_NAME_EMPTY(HttpStatus.BAD_REQUEST),
    TLS_REQUIRES_CERT(HttpStatus.BAD_REQUEST),
    INVALID_WORKSPACE_ROLE(HttpStatus.BAD_REQUEST),
    LLM_API_KEY_MISSING(HttpStatus.BAD_REQUEST),
    LLM_NO_CHAT_CONTENT(HttpStatus.BAD_REQUEST),
    LLM_NO_VISION(HttpStatus.BAD_REQUEST),
    LLM_UPSTREAM_ERROR(HttpStatus.BAD_REQUEST),
    MESSAGE_OR_ATTACHMENT_REQUIRED(HttpStatus.BAD_REQUEST),
    NEED_SERVER_OR_ENDPOINT(HttpStatus.BAD_REQUEST),
    ENDPOINT_NOT_BELONG_TO_SERVER(HttpStatus.BAD_REQUEST),
    CANNOT_REMOVE_OWNER(HttpStatus.BAD_REQUEST),
    CANNOT_TRANSFER_TO_SELF(HttpStatus.BAD_REQUEST),
    ATTACHMENT_SIZE_LIMIT(HttpStatus.BAD_REQUEST),
    ATTACHMENT_UNSUPPORTED(HttpStatus.BAD_REQUEST),
    ATTACHMENT_PARSE_FAILED(HttpStatus.BAD_REQUEST),
    OSS_NOT_CONFIGURED(HttpStatus.BAD_REQUEST),
    OSS_WRITE_FAILED(HttpStatus.BAD_REQUEST),
    OSS_READ_FAILED(HttpStatus.BAD_REQUEST),
    SCRIPT_REQUIRES_LANG_CONTENT(HttpStatus.BAD_REQUEST),
    SCRIPT_LANGUAGE_UNAVAILABLE(HttpStatus.BAD_REQUEST),
    SCRIPT_EXECUTION_FAILED(HttpStatus.BAD_REQUEST),
    SCRIPT_EXECUTION_TIMEOUT(HttpStatus.BAD_REQUEST),
    ONLY_RECORD_OWN_SERVER(HttpStatus.BAD_REQUEST),
    NO_RECORDABLE_ROUTE(HttpStatus.BAD_REQUEST),
    SYSTEM_TEMPLATE_CANNOT_DELETE(HttpStatus.BAD_REQUEST),
    MOCK_PLAN_EMPTY(HttpStatus.BAD_REQUEST),
    MOCK_PLAN_INVALID(HttpStatus.BAD_REQUEST),
    MOCK_PLAN_HTTP_ONLY(HttpStatus.BAD_REQUEST),
    CONVERSATION_ARCHIVED(HttpStatus.BAD_REQUEST),
    INVALID_USER_STATUS(HttpStatus.BAD_REQUEST),
    PROTOCOL_NOT_SUPPORTED(HttpStatus.BAD_REQUEST),
    INVALID_PERMISSION_CODE(HttpStatus.BAD_REQUEST),
    SCHEMA_VIOLATION(HttpStatus.BAD_REQUEST),

    // ── 403 资源归属 / 内置实体保护 / 角色语义（Service 层资源授权按业务语义一场景一码） ──
    USER_DISABLED(HttpStatus.FORBIDDEN),
    ADMIN_CANNOT_CREATE_WORKSPACE(HttpStatus.FORBIDDEN),
    ADMIN_CANNOT_CREATE_CONVERSATION(HttpStatus.FORBIDDEN),
    ADMIN_CANNOT_MANAGE_MEMBERS(HttpStatus.FORBIDDEN),
    ADMIN_ONLY_VIEW(HttpStatus.FORBIDDEN),
    ADMIN_CANNOT_DISABLE(HttpStatus.FORBIDDEN),
    ROLE_SYSTEM_LOCKED(HttpStatus.FORBIDDEN),
    ROLE_PERMISSIONS_LOCKED(HttpStatus.FORBIDDEN),
    ADMIN_ROLE_ASSIGN_FORBIDDEN(HttpStatus.FORBIDDEN),
    ADMIN_ACCOUNT_LOCKED(HttpStatus.FORBIDDEN),
    WORKSPACE_FORBIDDEN(HttpStatus.FORBIDDEN),
    SERVER_FORBIDDEN(HttpStatus.FORBIDDEN),
    ENDPOINT_FORBIDDEN(HttpStatus.FORBIDDEN),
    TEMPLATE_FORBIDDEN(HttpStatus.FORBIDDEN),
    API_KEY_FORBIDDEN(HttpStatus.FORBIDDEN),
    ATTACHMENT_FORBIDDEN(HttpStatus.FORBIDDEN),
    CONVERSATION_FORBIDDEN(HttpStatus.FORBIDDEN),
    REQUEST_LOG_FORBIDDEN(HttpStatus.FORBIDDEN),
    DASHBOARD_FORBIDDEN(HttpStatus.FORBIDDEN),

    // ── 404 资源不存在 ──
    SERVER_NOT_FOUND(HttpStatus.NOT_FOUND),
    ENDPOINT_NOT_FOUND(HttpStatus.NOT_FOUND),
    SCENE_NOT_FOUND(HttpStatus.NOT_FOUND),
    WORKSPACE_NOT_FOUND(HttpStatus.NOT_FOUND),
    USER_NOT_FOUND(HttpStatus.NOT_FOUND),
    CONVERSATION_NOT_FOUND(HttpStatus.NOT_FOUND),
    CONVERSATION_SERVER_NOT_FOUND(HttpStatus.NOT_FOUND),
    TEMPLATE_NOT_FOUND(HttpStatus.NOT_FOUND),
    ATTACHMENT_NOT_FOUND(HttpStatus.NOT_FOUND),
    API_KEY_NOT_FOUND(HttpStatus.NOT_FOUND),
    REQUEST_LOG_NOT_FOUND(HttpStatus.NOT_FOUND),
    MOCK_PLAN_NOT_FOUND(HttpStatus.NOT_FOUND),
    ROLE_NOT_FOUND(HttpStatus.NOT_FOUND),
    WORKSPACE_MEMBER_NOT_FOUND(HttpStatus.NOT_FOUND),
    AGENT_RUN_NOT_FOUND(HttpStatus.NOT_FOUND),
    MESSAGE_NOT_FOUND(HttpStatus.NOT_FOUND),

    // ── 409 唯一性与状态冲突 ──
    USERNAME_EXISTS(HttpStatus.CONFLICT),
    SERVER_NAME_EXISTS(HttpStatus.CONFLICT),
    PORT_IN_USE(HttpStatus.CONFLICT),
    SERVER_NOT_RUNNING(HttpStatus.CONFLICT),
    ROUTE_CONFLICT(HttpStatus.CONFLICT),
    SCENE_MATCH_CONFLICT(HttpStatus.CONFLICT),
    AGENT_RUN_ACTIVE(HttpStatus.CONFLICT),
    AGENT_RUN_NOT_CANCELLABLE(HttpStatus.CONFLICT),
    ROLE_NAME_EXISTS(HttpStatus.CONFLICT),
    ROLE_IN_USE(HttpStatus.CONFLICT),

    // ── 500 运行态失败 ──
    SERVER_START_FAILED(HttpStatus.INTERNAL_SERVER_ERROR);

    private final HttpStatus status;

    /** HTTP 状态取标准 HttpStatus 枚举常量。 */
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
