package io.mockx.service.response.admin;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;


@Schema(description = "管理端当前身份响应载体")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class AdminMeResp {

    @Schema(description = "管理员 ID")
    private Long adminId;

    @Schema(description = "登录名")
    private String username;

    @Schema(description = "显示名")
    private String name;

    @Schema(description = "固定角色：SUPER/OPS/AUDITOR")
    private String role;

    @Schema(description = "账号状态")
    private String status;
}
