package io.mockx.service.controller;

import io.mockx.common.web.Result;
import io.mockx.common.web.PageResp;
import java.util.Map;
import io.mockx.service.request.user.CreateUserReq;
import io.mockx.service.response.user.CreateUserResp;
import io.mockx.service.request.user.ResetPasswordReq;
import io.mockx.service.request.user.UpdateUserReq;
import io.mockx.service.response.user.PageUserItem;
import io.mockx.service.service.UserService;
import io.swagger.v3.oas.annotations.Operation;

import jakarta.validation.Valid;

import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;
import io.mockx.service.request.user.PageUsersReq;
import org.springframework.web.bind.annotation.ModelAttribute;


@Validated
@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @Operation(summary = "创建用户并返回用户详情")
    @PostMapping
    @PreAuthorize("hasAuthority('user:list:create')")
    public Result<CreateUserResp> create(@Valid @RequestBody CreateUserReq request) {
        return Result.success(userService.create(request));
    }

    @Operation(summary = "修改指定用户的姓名与角色")
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('user:list:update')")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody UpdateUserReq request) {
        userService.update(id, request);
        return Result.success();
    }

    @Operation(summary = "重置指定用户的登录密码")
    @PostMapping("/{id}/reset-password")
    @PreAuthorize("hasAuthority('user:list:reset_password')")
    public Result<Void> resetPassword(@PathVariable Long id, @Valid @RequestBody ResetPasswordReq request) {
        userService.resetPassword(id, request.getNewPassword());
        return Result.success();
    }

    @Operation(summary = "启用指定用户账号")
    @PostMapping("/{id}/enable")
    @PreAuthorize("hasAuthority('user:list:enable')")
    public Result<Void> enable(@PathVariable Long id) {
        userService.enable(id);
        return Result.success();
    }

    @Operation(summary = "禁用指定用户账号")
    @PostMapping("/{id}/disable")
    @PreAuthorize("hasAuthority('user:list:disable')")
    public Result<Void> disable(@PathVariable Long id) {
        userService.disable(id);
        return Result.success();
    }

    @Operation(summary = "分页查询用户列表")
    @GetMapping
    @PreAuthorize("hasAuthority('user:list')")
    public Result<PageResp<PageUserItem>> page(@Valid @ModelAttribute PageUsersReq request) {
        return Result.success(userService.page(request.safePageNumber(), request.safePageSize(), request.getStatus(), request.getKeyword()));
    }

    @Operation(summary = "按账号状态分组计数（筛选 Tabs 徽标）：与列表同关键字条件去掉状态维度")
    @GetMapping("/stats")
    @PreAuthorize("hasAuthority('user:list')")
    public Result<Map<String, Long>> stats(@RequestParam(value = "keyword", required = false) String keyword) {
        return Result.success(userService.stats(keyword));
    }
}
