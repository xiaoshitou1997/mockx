package io.mockx.service.request.auth;

import io.mockx.service.validation.Utf8ByteSize;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Schema(description = "用户修改自身登录密码请求载体")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ChangePasswordReq {
    @Schema(description = "原登录密码明文，必填")
    @NotBlank(message = "{validation.login.password.notBlank}")
    @ToString.Exclude
    private String oldPassword;

    @Schema(description = "新登录密码明文，必填，长度 6-64 字符，UTF-8 字节数不超过 72（bcrypt 输入上限）")
    @NotBlank(message = "{validation.password.newPassword.notBlank}")
    @Size(min = 6, max = 64, message = "{validation.password.newPassword.size}")
    @Utf8ByteSize(max = 72, message = "{validation.password.utf8Bytes.size}")
    @ToString.Exclude
    private String newPassword;
}
