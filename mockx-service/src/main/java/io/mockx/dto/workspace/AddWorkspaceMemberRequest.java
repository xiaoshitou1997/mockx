package io.mockx.dto.workspace;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 添加工作区成员请求：role 取值域（EDITOR/VIEWER）在 Service 校验（40004）。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AddWorkspaceMemberRequest {

    @NotBlank(message = "{validation.workspaceMember.username.notBlank}")
    private String username;

    @NotBlank(message = "{validation.workspaceMember.role.notBlank}")
    private String role;
}
