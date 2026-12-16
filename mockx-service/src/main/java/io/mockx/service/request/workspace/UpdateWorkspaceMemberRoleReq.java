package io.mockx.service.request.workspace;

import io.mockx.service.entity.enums.WorkspaceMemberRoleEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;


@Schema(description = "修改工作区成员角色请求")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class UpdateWorkspaceMemberRoleReq {

    @Schema(description = "成员的新工作区角色，必填，取值 EDITOR/VIEWER")
    @NotNull(message = "{validation.workspaceMemberRole.role.notNull}")
    private WorkspaceMemberRoleEnum role;
}
