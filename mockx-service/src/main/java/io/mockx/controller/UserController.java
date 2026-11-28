package io.mockx.controller;

import io.mockx.common.web.ApiResponse;
import io.mockx.enums.Permission;
import io.mockx.security.RequirePermission;
import io.mockx.common.web.Page;
import io.mockx.dto.user.CreateUserRequest;
import io.mockx.dto.user.ResetPasswordRequest;
import io.mockx.dto.user.UpdateUserRequest;
import io.mockx.dto.user.UserView;
import io.mockx.service.UserService;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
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

@Validated
@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @PostMapping
    @RequirePermission(Permission.USER_CREATE)
    public ApiResponse<UserView> create(@Valid @RequestBody CreateUserRequest request) {
        return ApiResponse.ok(userService.create(request));
    }

    @PutMapping("/{id}")
    @RequirePermission(Permission.USER_UPDATE)
    public ApiResponse<UserView> update(@PathVariable Long id, @Valid @RequestBody UpdateUserRequest request) {
        return ApiResponse.ok(userService.update(id, request));
    }

    @PostMapping("/{id}/reset-password")
    @RequirePermission(Permission.USER_RESET_PASSWORD)
    public ApiResponse<Void> resetPassword(@PathVariable Long id, @Valid @RequestBody ResetPasswordRequest request) {
        userService.resetPassword(id, request.getNewPassword());
        return ApiResponse.ok();
    }

    @PostMapping("/{id}/enable")
    @RequirePermission(Permission.USER_DISABLE)
    public ApiResponse<UserView> enable(@PathVariable Long id) {
        return ApiResponse.ok(userService.setStatus(id, true));
    }

    @PostMapping("/{id}/disable")
    @RequirePermission(Permission.USER_DISABLE)
    public ApiResponse<UserView> disable(@PathVariable Long id) {
        return ApiResponse.ok(userService.setStatus(id, false));
    }

    @GetMapping
    @RequirePermission(Permission.USER_VIEW)
    public ApiResponse<Page<UserView>> page(
            @RequestParam(defaultValue = "1") @Min(value = 1, message = "{validation.page.page.min}") long page,
            @RequestParam(defaultValue = "10") @Min(value = 1, message = "{validation.page.size.min}") @Max(value = 100, message = "{validation.page.size.max}") long size,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(userService.page(page, size, status, keyword));
    }
}
