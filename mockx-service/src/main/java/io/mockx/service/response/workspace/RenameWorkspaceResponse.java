package io.mockx.service.response.workspace;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;


/**
 * 重命名工作区响应载体
 * 单对象响应按规范平铺业务字段（不嵌套行对象）；行元素复制构造器供 Service 出口转换使用
 */
@Schema(description = "重命名工作区响应载体")
@Data
@AllArgsConstructor
public class RenameWorkspaceResponse {
    @Schema(description = "工作区 ID")
    private Long id;
    @Schema(description = "工作区名称")
    private String name;
    @Schema(description = "当前用户在该工作区中的角色，取值 OWNER/EDITOR/VIEWER")
    private String role;

    public RenameWorkspaceResponse(ListWorkspaceResponseItem workspace) {
        this.id = workspace.getId();
        this.name = workspace.getName();
        this.role = workspace.getRole();
    }
}
