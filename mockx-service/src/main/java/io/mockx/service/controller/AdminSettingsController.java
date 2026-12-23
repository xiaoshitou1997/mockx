package io.mockx.service.controller;

import io.mockx.service.entity.enums.AuditEventEnum;
import io.mockx.service.web.Audited;

import io.mockx.common.error.Asserts;
import io.mockx.common.error.CommonErrorCodeEnum;
import io.mockx.common.web.Result;
import io.mockx.service.entity.enums.AdminRoleEnum;
import io.mockx.service.exception.UserErrorCodeEnum;
import io.mockx.service.request.admin.UpdateSettingsReq;
import io.mockx.service.response.admin.GetSettingsResp;
import io.mockx.service.service.SettingsService;
import io.mockx.service.service.security.SecurityUtils;
import io.mockx.service.service.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;


/**
 * 管理台系统设置（平台设计 D2）：读=任一管理角色；写=SUPER/OPS（AUDITOR 只读），前端禁用+后端守卫双层。
 */
@RestController
@RequestMapping("/admin-api/settings")
public class AdminSettingsController {

    private final SettingsService settingsService;

    public AdminSettingsController(SettingsService settingsService) {
        this.settingsService = settingsService;
    }

    @Operation(summary = "查询系统设置")
    @GetMapping
    public Result<GetSettingsResp> get() {
        requireAnyAdminRole();
        return Result.success(settingsService.get());
    }

    @Operation(summary = "更新系统设置（审计 SETTINGS_UPDATE）")
    @Audited(AuditEventEnum.SETTING_UPDATE)
    @PutMapping
    public Result<Void> update(@Valid @RequestBody UpdateSettingsReq request) {
        requireWriteRole();
        settingsService.update(request);
        return Result.success();
    }

    private void requireAnyAdminRole() {
        UserPrincipal principal = SecurityUtils.current();
        Asserts.notNull(principal, CommonErrorCodeEnum.COMMON_UNAUTHORIZED);
        try {
            AdminRoleEnum.valueOf(principal.getRole());
        } catch (IllegalArgumentException e) {
            throw Asserts.fail(CommonErrorCodeEnum.COMMON_FORBIDDEN);
        }
    }

    private void requireWriteRole() {
        UserPrincipal principal = SecurityUtils.current();
        Asserts.notNull(principal, CommonErrorCodeEnum.COMMON_UNAUTHORIZED);
        AdminRoleEnum role;
        try {
            role = AdminRoleEnum.valueOf(principal.getRole());
        } catch (IllegalArgumentException e) {
            throw Asserts.fail(CommonErrorCodeEnum.COMMON_FORBIDDEN);
        }
        Asserts.isTrue(role == AdminRoleEnum.SUPER || role == AdminRoleEnum.OPS, CommonErrorCodeEnum.COMMON_FORBIDDEN);
    }
}
