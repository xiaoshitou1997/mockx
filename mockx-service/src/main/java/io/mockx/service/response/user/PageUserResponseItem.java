package io.mockx.service.response.user;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;


@Schema(description = "用户列表行视图载体")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PageUserResponseItem {
    @Schema(description = "用户主键 ID")
    private Long id;
    @Schema(description = "登录用户名")
    private String username;
    @Schema(description = "用户显示姓名")
    private String name;
    @Schema(description = "用户所属角色名称")
    private String role;
    @Schema(description = "账号状态，取值 ENABLED/DISABLED")
    private String status;
    @Schema(description = "账号创建时间")
    private Instant createdAt;
    @Schema(description = "权限点编码列表，列表接口不返回该字段（为空）")
    private List<String> permissionCodes;
}
