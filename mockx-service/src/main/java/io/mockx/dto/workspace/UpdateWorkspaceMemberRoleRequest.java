package io.mockx.dto.workspace;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 修改工作区成员角色请求：role 取值域（EDITOR/VIEWER）在 Service 校验（40004）。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class UpdateWorkspaceMemberRoleRequest {

    @NotBlank(message = "{validation.workspaceMemberRole.role.notBlank}")
    private String role;
}
