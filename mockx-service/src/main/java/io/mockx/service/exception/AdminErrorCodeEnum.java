package io.mockx.service.exception;

import io.mockx.common.error.ErrorCode;
import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum AdminErrorCodeEnum implements ErrorCode {
    ADMIN_ONLY_VIEW(HttpStatus.FORBIDDEN, 111001),
    ADMIN_CANNOT_CREATE_WORKSPACE(HttpStatus.FORBIDDEN, 111002),
    ADMIN_CANNOT_CREATE_CONVERSATION(HttpStatus.FORBIDDEN, 111003),
    ADMIN_CANNOT_MANAGE_MEMBERS(HttpStatus.FORBIDDEN, 111004),
    ADMIN_CANNOT_DISABLE(HttpStatus.FORBIDDEN, 111005),
    ADMIN_PASSWORD_RESET_FORBIDDEN(HttpStatus.FORBIDDEN, 111006),
    ADMIN_ROLE_ASSIGN_FORBIDDEN(HttpStatus.FORBIDDEN, 111007),
    ADMIN_ACCOUNT_LOCKED(HttpStatus.FORBIDDEN, 111008),
    DASHBOARD_FORBIDDEN(HttpStatus.FORBIDDEN, 111009),
    /** M2 管理台：工作区归属转移目标用户被禁用（409 与 WORKSPACE_REQUIRED 域区分，归属治理拒绝态）。 */
    ADMIN_TRANSFER_TARGET_DISABLED(HttpStatus.CONFLICT, 111010);

    private final HttpStatus status;
    private final int code;

    AdminErrorCodeEnum(HttpStatus status, int code) {
        this.status = status;
        this.code = code;
    }
}
