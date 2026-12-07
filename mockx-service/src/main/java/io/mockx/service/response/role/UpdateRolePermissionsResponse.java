package io.mockx.service.response.role;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

/**
 * 更新角色权限响应载体
 * 单对象响应按规范平铺业务字段（不嵌套行对象）；行元素复制构造器供 Service 出口转换使用
 */
@Schema(description = "更新角色权限响应载体")
@Data
@AllArgsConstructor
public class UpdateRolePermissionsResponse {
    @Schema(description = "角色主键 ID")
    private Long id;
    @Schema(description = "角色名称")
    private String name;
    @Schema(description = "角色描述")
    private String description;
    @Schema(description = "是否系统内置角色，内置角色的改名、删除与权限调整均被禁止")
    private Boolean system;
    @Schema(description = "角色已绑定的权限点编码列表")
    private List<String> permissions;

    public UpdateRolePermissionsResponse(ListRoleResponseItem role) {
        this.id = role.getId();
        this.name = role.getName();
        this.description = role.getDescription();
        this.system = role.getSystem();
        this.permissions = role.getPermissions();
    }
}
