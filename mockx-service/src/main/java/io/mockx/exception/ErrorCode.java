package io.mockx.exception;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum ErrorCode {

    // ── 400 Bad Request ──
    BAD_REQUEST(40000, 400, "请求参数错误"),
    WORKSPACE_REQUIRED(40001, 400, "缺少 Workspace 上下文"),
    WORKSPACE_NAME_EMPTY(40002, 400, "Workspace 名称不能为空"),
    TLS_REQUIRES_CERT(40003, 400, "启用 TLS 需上传证书和私钥"),
    INVALID_WORKSPACE_ROLE(40004, 400, "无效 Workspace 角色"),
    LLM_API_KEY_MISSING(40005, 400, "LLM API key 未配置"),
    LLM_NO_CHAT_CONTENT(40006, 400, "LLM 响应没有聊天内容"),
    LLM_NO_VISION(40007, 400, "当前 LLM 不支持图片附件"),
    LLM_UPSTREAM_ERROR(40030, 400, "LLM 上游服务异常（限流或不可用），请稍后重试"),
    MESSAGE_OR_ATTACHMENT_REQUIRED(40008, 400, "消息或附件不能为空"),
    NEED_SERVER_OR_ENDPOINT(40009, 400, "需要 serverId 或 endpointId"),
    ENDPOINT_NOT_BELONG_TO_SERVER(40010, 400, "Endpoint 不属于该 Server"),
    CANNOT_REMOVE_OWNER(40011, 400, "不能移除所有者，请先转让工作区"),
    CANNOT_TRANSFER_TO_SELF(40012, 400, "不能转让给自己"),
    ATTACHMENT_SIZE_LIMIT(40013, 400, "附件必须在 20MB 以内"),
    ATTACHMENT_UNSUPPORTED(40014, 400, "不支持的附件类型"),
    ATTACHMENT_PARSE_FAILED(40015, 400, "附件上传或解析失败"),
    OSS_NOT_CONFIGURED(40016, 400, "对象存储环境变量未配置"),
    OSS_WRITE_FAILED(40017, 400, "对象存储写入失败"),
    OSS_READ_FAILED(40018, 400, "对象存储读取失败"),
    SCRIPT_REQUIRES_LANG_CONTENT(40019, 400, "脚本响应需要语言和脚本内容"),
    SCRIPT_LANGUAGE_UNAVAILABLE(40020, 400, "脚本语言不可用"),
    ONLY_RECORD_OWN_SERVER(40021, 400, "只能录制该 Server 的请求日志"),
    NO_RECORDABLE_ROUTE(40022, 400, "日志没有可录制的路由"),
    SYSTEM_TEMPLATE_CANNOT_DELETE(40023, 400, "系统内置模板不可删除"),
    MOCK_PLAN_EMPTY(40024, 400, "Mock 方案不能为空"),
    MOCK_PLAN_INVALID(40025, 400, "Mock 方案无效"),
    MOCK_PLAN_HTTP_ONLY(40026, 400, "当前 Mock 方案仅支持 HTTP Server"),
    CONVERSATION_ARCHIVED(40027, 400, "已归档的 Conversation 不可修改"),
    INVALID_USER_STATUS(40028, 400, "无效用户状态"),
    PROTOCOL_NOT_SUPPORTED(40029, 400, "该协议不在平台支持范围内"),

    // ── 401 Unauthorized ──
    UNAUTHORIZED(40100, 401, "未认证或登录已过期"),
    LOGIN_FAILED(40104, 401, "用户名或密码错误"),

    // ── 403 Forbidden ──
    FORBIDDEN(40300, 403, "无权访问"),
    USER_DISABLED(40302, 403, "用户已被禁用"),
    ADMIN_CANNOT_CREATE_WORKSPACE(40303, 403, "管理员不能创建 Workspace"),
    ADMIN_CANNOT_CREATE_CONVERSATION(40304, 403, "管理员不能创建对话"),
    ADMIN_CANNOT_MANAGE_MEMBERS(40305, 403, "管理员不能管理 Workspace 成员"),
    ADMIN_ONLY_VIEW(40306, 403, "管理员只能查看业务配置"),
    OLD_PASSWORD_WRONG(40307, 400, "旧密码不正确"),
    ADMIN_CANNOT_DISABLE(40308, 403, "管理员账号不可禁用"),

    // ── 404 Not Found ──
    NOT_FOUND(40400, 404, "资源不存在"),
    SERVER_NOT_FOUND(40401, 404, "Server 不存在"),
    ENDPOINT_NOT_FOUND(40402, 404, "Endpoint 不存在"),
    SCENE_NOT_FOUND(40403, 404, "Scene 不存在"),
    WORKSPACE_NOT_FOUND(40404, 404, "Workspace 不存在"),
    USER_NOT_FOUND(40405, 404, "用户不存在"),
    CONVERSATION_NOT_FOUND(40406, 404, "Conversation 不存在"),
    CONVERSATION_SERVER_NOT_FOUND(40407, 404, "会话所属 Server 不存在"),
    TEMPLATE_NOT_FOUND(40408, 404, "模板不存在"),
    ATTACHMENT_NOT_FOUND(40409, 404, "附件不存在"),
    API_KEY_NOT_FOUND(40410, 404, "API Key 不存在"),
    REQUEST_LOG_NOT_FOUND(40411, 404, "请求日志不存在"),
    MOCK_PLAN_NOT_FOUND(40412, 404, "Mock 方案不存在"),

    // ── 409 Conflict ──
    CONFLICT(40900, 409, "资源冲突"),
    USERNAME_EXISTS(41001, 409, "用户名已存在"),
    SERVER_NAME_EXISTS(42001, 409, "同名 Server 已存在"),
    PORT_IN_USE(42002, 409, "端口已被占用"),
    SERVER_NOT_RUNNING(42005, 409, "Server 未处于运行状态"),
    ROUTE_CONFLICT(43001, 409, "业务路由与已有 Endpoint 冲突"),
    SCENE_MATCH_CONFLICT(43003, 409, "存在相同匹配条件的 Scene"),
    AGENT_RUN_ACTIVE(43006, 409, "当前会话已有运行中的 Agent"),

    // ── 400 Validation ──
    SCHEMA_VIOLATION(43004, 400, "配置不满足协议 Schema 约束"),

    // ── 500 Internal ──
    SERVER_START_FAILED(42004, 500, "Server 启动失败"),
    INTERNAL_ERROR(50000, 500, "服务器内部错误");

    private final int code;
    private final int httpStatus;
    private final String defaultMessage;
}
