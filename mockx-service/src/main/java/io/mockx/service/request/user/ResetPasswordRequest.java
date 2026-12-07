package io.mockx.service.request.user;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;


@Schema(description = "重置用户密码请求载体")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ResetPasswordRequest {
    @Schema(description = "新登录密码明文，必填，长度 6-64 字符")
    @NotBlank(message = "{validation.password.newPassword.notBlank}")
    @Size(min = 6, max = 64, message = "{validation.password.newPassword.size}")
    private String newPassword;
}
