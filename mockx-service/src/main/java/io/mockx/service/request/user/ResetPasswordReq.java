package io.mockx.service.request.user;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import jakarta.validation.constraints.NotBlank;
import io.mockx.service.validation.Utf8ByteSize;
import jakarta.validation.constraints.Size;


@Schema(description = "重置用户密码请求载体")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ResetPasswordReq {
    @Schema(description = "新登录密码明文，必填，长度 6-64 字符，UTF-8 字节数不超过 72（bcrypt 输入上限）")
    @NotBlank(message = "{validation.password.newPassword.notBlank}")
    @Size(min = 6, max = 64, message = "{validation.password.newPassword.size}")
    @Utf8ByteSize(max = 72, message = "{validation.password.utf8Bytes.size}")
    private String newPassword;
}
