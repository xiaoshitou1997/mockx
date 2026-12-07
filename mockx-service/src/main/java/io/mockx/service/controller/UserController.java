package io.mockx.service.controller;

import io.mockx.common.web.Result;
import io.mockx.common.web.Page;
import io.mockx.service.request.user.CreateUserRequest;
import io.mockx.service.response.user.CreateUserResponse;
import io.mockx.service.response.user.DisableUserResponse;
import io.mockx.service.response.user.EnableUserResponse;
import io.mockx.service.request.user.ResetPasswordRequest;
import io.mockx.service.request.user.UpdateUserRequest;
import io.mockx.service.response.user.UpdateUserResponse;
import io.mockx.service.response.user.ListUserRow;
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
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;
import io.mockx.service.request.user.ListUsersRequest;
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
    public Result<CreateUserResponse> create(@Valid @RequestBody CreateUserRequest request) {
        return Result.success(new CreateUserResponse(userService.create(request)));
    }

    @Operation(summary = "修改指定用户的姓名与角色")
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('user:list:update')")
    public Result<UpdateUserResponse> update(@PathVariable Long id, @Valid @RequestBody UpdateUserRequest request) {
        return Result.success(new UpdateUserResponse(userService.update(id, request)));
    }

    @Operation(summary = "重置指定用户的登录密码")
    @PostMapping("/{id}/reset-password")
    @PreAuthorize("hasAuthority('user:list:reset_password')")
    public Result<Void> resetPassword(@PathVariable Long id, @Valid @RequestBody ResetPasswordRequest request) {
        userService.resetPassword(id, request.getNewPassword());
        return Result.success();
    }

    @Operation(summary = "启用指定用户账号")
    @PostMapping("/{id}/enable")
    @PreAuthorize("hasAuthority('user:list:enable')")
    public Result<EnableUserResponse> enable(@PathVariable Long id) {
        return Result.success(new EnableUserResponse(userService.setStatus(id, true)));
    }

    @Operation(summary = "禁用指定用户账号")
    @PostMapping("/{id}/disable")
    @PreAuthorize("hasAuthority('user:list:disable')")
    public Result<DisableUserResponse> disable(@PathVariable Long id) {
        return Result.success(new DisableUserResponse(userService.setStatus(id, false)));
    }

    @Operation(summary = "分页查询用户列表")
    @GetMapping
    @PreAuthorize("hasAuthority('user:list')")
    public Result<Page<ListUserRow>> page(@Valid @ModelAttribute ListUsersRequest request) {
        return Result.success(userService.page(request.getPage(), request.getSize(), request.getStatus(), request.getKeyword()));
    }
}
