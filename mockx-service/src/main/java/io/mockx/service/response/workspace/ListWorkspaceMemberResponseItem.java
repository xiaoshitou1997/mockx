package io.mockx.service.response.workspace;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;


@Schema(description = "工作区成员行")
@Data
@AllArgsConstructor
public class ListWorkspaceMemberResponseItem {

    @Schema(description = "成员用户 ID")
    private Long userId;

    @Schema(description = "成员登录用户名")
    private String username;

    @Schema(description = "成员显示名称")
    private String name;

    @Schema(description = "成员在工作区中的角色，取值 OWNER/EDITOR/VIEWER")
    private String role;
}
