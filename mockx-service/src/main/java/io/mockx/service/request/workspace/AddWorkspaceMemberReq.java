package io.mockx.service.request.workspace;

import io.mockx.service.entity.enums.WorkspaceMemberRoleEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;


@Schema(description = "添加工作区成员请求")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AddWorkspaceMemberReq {

    @Schema(description = "待加入成员的登录用户名，必填，最长 64 字符")
    @NotBlank(message = "{validation.workspaceMember.username.notBlank}")
    @Size(max = 64, message = "{validation.workspaceMember.username.size}")
    private String username;

    @Schema(description = "分配给成员的工作区角色，必填，取值 EDITOR/VIEWER")
    @NotNull(message = "{validation.workspaceMember.role.notNull}")
    private WorkspaceMemberRoleEnum role;
}
