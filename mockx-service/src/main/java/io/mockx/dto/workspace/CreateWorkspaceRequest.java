package io.mockx.dto.workspace;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 创建工作区请求。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreateWorkspaceRequest {

    @NotBlank(message = "{validation.workspace.name.notBlank}")
    @Size(max = 128, message = "{validation.workspace.name.size}")
    private String name;
}
