package io.mockx.service.response.role;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import io.mockx.service.response.role.ListRoleRow;


@Schema(description = "更新角色权限响应载体")
@Data
@AllArgsConstructor
public class UpdateRolePermissionsResponse {
    @Schema(description = "更新后的角色视图")
    private ListRoleRow role;
}
