package io.mockx.service.request.workspace;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;


@Schema(description = "重命名工作区请求")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RenameWorkspaceRequest {

    @Schema(description = "新的工作区名称，必填且最长 128 个字符")
    @NotBlank(message = "{validation.workspace.name.notBlank}")
    @Size(max = 128, message = "{validation.workspace.name.size}")
    private String name;
}
