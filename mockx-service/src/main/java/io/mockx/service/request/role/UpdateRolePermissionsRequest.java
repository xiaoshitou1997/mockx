package io.mockx.service.request.role;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import jakarta.validation.constraints.NotNull;
import java.util.List;


@Schema(description = "覆盖角色权限点请求载体")
@Data
public class UpdateRolePermissionsRequest {
    @Schema(description = "权限点编码列表，必填，全量覆盖原有授权；传空列表表示清空权限")
    @NotNull(message = "{validation.rolePermissions.permissionCodes.notNull}")
    private List<String> permissionCodes;
}
