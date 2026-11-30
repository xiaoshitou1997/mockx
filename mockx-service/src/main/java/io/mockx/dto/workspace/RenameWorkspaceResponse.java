package io.mockx.dto.workspace;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

@Schema(description = "重命名工作区响应载体")
@Data
@AllArgsConstructor
public class RenameWorkspaceResponse {
    @Schema(description = "重命名后的工作区视图")
    private ListWorkspaceRow workspace;
}
