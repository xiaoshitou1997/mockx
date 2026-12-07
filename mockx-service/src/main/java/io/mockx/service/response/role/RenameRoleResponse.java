package io.mockx.service.response.role;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import io.mockx.service.response.role.ListRoleRow;


@Schema(description = "重命名角色响应载体")
@Data
@AllArgsConstructor
public class RenameRoleResponse {
    @Schema(description = "重命名后的角色视图")
    private ListRoleRow role;
}
