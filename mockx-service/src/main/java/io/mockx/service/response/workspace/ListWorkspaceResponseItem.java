package io.mockx.service.response.workspace;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;


@Schema(description = "工作区列表行")
@Data
@AllArgsConstructor
public class ListWorkspaceResponseItem {

    @Schema(description = "工作区 ID")
    private Long id;

    @Schema(description = "工作区名称")
    private String name;

    @Schema(description = "当前用户在该工作区中的角色，取值 OWNER/EDITOR/VIEWER")
    private String role;
}
