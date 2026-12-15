package io.mockx.service.request.user;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import jakarta.validation.constraints.NotBlank;
import io.mockx.service.validation.Utf8ByteSize;
import jakarta.validation.constraints.Size;


@Schema(description = "创建用户请求载体")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class CreateUserReq {
    @Schema(description = "用户名，必填，长度 3-64 字符，需全局唯一")
    @NotBlank(message = "{validation.user.username.notBlank}")
    @Size(min = 3, max = 64, message = "{validation.user.username.size}")
    private String username;

    @Schema(description = "初始登录密码明文，必填，长度 6-64 字符，UTF-8 字节数不超过 72（bcrypt 输入上限）")
    @NotBlank(message = "{validation.user.password.notBlank}")
    @Size(min = 6, max = 64, message = "{validation.user.password.size}")
    @Utf8ByteSize(max = 72, message = "{validation.password.utf8Bytes.size}")
    private String password;

    @Schema(description = "用户显示姓名，选填")
    private String name;
    @Schema(description = "分配的角色名称，选填，留空时使用默认角色；不允许分配 ADMIN 角色")
    private String role;
}
