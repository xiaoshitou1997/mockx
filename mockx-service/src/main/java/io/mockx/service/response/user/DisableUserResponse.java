package io.mockx.service.response.user;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.Instant;
import java.util.List;

/**
 * 禁用用户响应载体
 * 单对象响应按规范平铺业务字段（不嵌套行对象）；行元素复制构造器供 Service 出口转换使用
 */
@Schema(description = "禁用用户响应载体")
@Data
@AllArgsConstructor
public class DisableUserResponse {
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
    private List<String> permissions;

    public DisableUserResponse(ListUserResponseItem user) {
        this.id = user.getId();
        this.username = user.getUsername();
        this.name = user.getName();
        this.role = user.getRole();
        this.status = user.getStatus();
        this.createdAt = user.getCreatedAt();
        this.permissions = user.getPermissions();
    }
}
