package io.mockx.service.request.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Schema(description = "用户修改自身资料请求载体")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class UpdateProfileReq {
    @Schema(description = "用户显示姓名，选填，最长 64 字符")
    @Size(max = 64, message = "{validation.user.name.size}")
    private String name;
}
