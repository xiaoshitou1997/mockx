package io.mockx.service.response.role;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;


@Schema(description = "查询可分配权限点响应载体")
@Data
@AllArgsConstructor
public class ListRolePermissionsResponse {
    @Schema(description = "可分配给角色的权限点编码列表，按字典序排列")
    private List<String> permissionCodes;
}
