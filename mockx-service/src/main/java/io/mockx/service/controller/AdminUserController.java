package io.mockx.service.controller;

import io.mockx.common.web.PageResp;
import io.mockx.common.error.CommonErrorCodeEnum;
import io.mockx.common.error.Asserts;
import io.mockx.common.web.Result;
import io.mockx.service.entity.enums.AdminRoleEnum;
import io.mockx.service.service.security.SecurityUtils;
import io.mockx.service.service.security.UserPrincipal;
import io.mockx.service.request.admin.AdminSetQuotaReq;
import io.mockx.service.request.user.CreateUserReq;
import io.mockx.service.request.user.PageUsersReq;
import io.mockx.service.request.user.ResetPasswordReq;
import io.mockx.service.request.user.UpdateUserReq;
import io.mockx.service.response.user.CreateUserResp;
import io.mockx.service.response.user.PageUserItem;
import io.mockx.service.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;


/**
 * 管理端账号治理（/admin-api/users）：对业务用户（users 表）的治理动作。
 * 业务数据本身（workspace/endpoints/scenes）不经管理端修改——只读+治理红线。
 */
@RestController
@RequestMapping("/admin-api/users")
public class AdminUserController {

    private final UserService userService;

    public AdminUserController(UserService userService) {
        this.userService = userService;
    }

    @Operation(summary = "分页检索业务用户")
    @GetMapping("/page")
    public Result<PageResp<PageUserItem>> page(@Valid PageUsersReq request) {
        requireAnyAdminRole();
        // 分页参数可缺省（缺省 1/20）——P1b 缺陷：直接拆箱导致无参调用 500（M1 e2e 首次暴露）
        return Result.success(userService.page(
                request.getPageNumber() == null ? 1L : request.getPageNumber(),
                request.getPageSize() == null ? 20L : request.getPageSize(),
                request.getStatus(), request.getKeyword()));
    }

    @Operation(summary = "业务用户量状态统计")
    @GetMapping("/stats")
    public Result<Map<String, Long>> stats(String keyword) {
        requireAnyAdminRole();
        return Result.success(userService.stats(keyword));
    }

    @Operation(summary = "新建业务用户")
    @PostMapping
    public Result<CreateUserResp> create(@Valid @RequestBody CreateUserReq request) {
        requireWriteRole();
        return Result.success(userService.create(request));
    }

    @Operation(summary = "更新业务用户资料与角色")
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody UpdateUserReq request) {
        requireWriteRole();
        userService.update(id, request);
        return Result.success(null);
    }

    @Operation(summary = "重置业务用户密码")
    @PutMapping("/{id}/reset-password")
    public Result<Void> resetPassword(@PathVariable Long id, @Valid @RequestBody ResetPasswordReq request) {
        requireWriteRole();
        userService.resetPassword(id, request.getNewPassword());
        return Result.success(null);
    }

    @Operation(summary = "启用业务用户")
    @PutMapping("/{id}/enable")
    public Result<Void> enable(@PathVariable Long id) {
        requireWriteRole();
        userService.enable(id);
        return Result.success(null);
    }

    @Operation(summary = "禁用业务用户")
    @PutMapping("/{id}/disable")
    public Result<Void> disable(@PathVariable Long id) {
        requireWriteRole();
        userService.disable(id);
        return Result.success(null);
    }

    @Operation(summary = "设置业务用户配额（null=保持不变）")
    @PutMapping("/{id}/quota")
    public Result<Void> setQuota(@PathVariable Long id, @Valid @RequestBody AdminSetQuotaReq request) {
        requireWriteRole();
        userService.updateQuota(id, request.getQuotaServer(), request.getQuotaEndpoint(), request.getQuotaRps());
        return Result.success(null);
    }

    /** 管理端读面：SUPER/OPS/AUDITOR 皆可（链内已认证，角色断言双保险）。 */
    private void requireAnyAdminRole() {
        UserPrincipal principal = SecurityUtils.current();
        Asserts.notNull(principal, CommonErrorCodeEnum.COMMON_UNAUTHORIZED);
        try {
            AdminRoleEnum.valueOf(principal.getRole());
        } catch (IllegalArgumentException e) {
            throw Asserts.fail(CommonErrorCodeEnum.COMMON_FORBIDDEN);
        }
    }

    /** 管理端写面：仅 SUPER/OPS；AUDITOR 只读。 */
    private void requireWriteRole() {
        UserPrincipal principal = SecurityUtils.current();
        Asserts.notNull(principal, CommonErrorCodeEnum.COMMON_UNAUTHORIZED);
        AdminRoleEnum role;
        try {
            role = AdminRoleEnum.valueOf(principal.getRole());
        } catch (IllegalArgumentException e) {
            throw Asserts.fail(CommonErrorCodeEnum.COMMON_FORBIDDEN);
        }
        Asserts.isTrue(role == AdminRoleEnum.SUPER || role == AdminRoleEnum.OPS,
                CommonErrorCodeEnum.COMMON_FORBIDDEN);
    }
}
