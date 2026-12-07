package io.mockx.service.request.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import jakarta.validation.constraints.NotBlank;


@Schema(description = "账号密码登录请求载体")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class LoginRequest {
    @Schema(description = "登录用户名，必填")
    @NotBlank(message = "{validation.login.username.notBlank}")
    private String username;
    @Schema(description = "登录密码明文，必填")
    @NotBlank(message = "{validation.login.password.notBlank}")
    @ToString.Exclude
    private String password;
}
