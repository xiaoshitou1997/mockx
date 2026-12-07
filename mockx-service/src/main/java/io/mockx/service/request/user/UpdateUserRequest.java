package io.mockx.service.request.user;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import jakarta.validation.constraints.Size;


@Schema(description = "修改用户信息请求载体")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class UpdateUserRequest {
    @Schema(description = "用户显示姓名，选填，最长 64 字符")
    @Size(max = 64, message = "{validation.user.name.size}")
    private String name;

    @Schema(description = "目标角色名称，选填，最长 64 字符；ADMIN 账号禁止改角色")
    @Size(max = 64, message = "{validation.user.role.size}")
    private String role;
}
