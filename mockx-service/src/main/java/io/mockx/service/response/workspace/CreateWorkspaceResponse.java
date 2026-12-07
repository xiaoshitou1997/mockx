package io.mockx.service.response.workspace;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import io.mockx.service.response.workspace.ListWorkspaceRow;

@Schema(description = "创建工作区响应载体")
@Data
@AllArgsConstructor
public class CreateWorkspaceResponse {
    @Schema(description = "创建成功的工作区视图")
    private ListWorkspaceRow workspace;
}
