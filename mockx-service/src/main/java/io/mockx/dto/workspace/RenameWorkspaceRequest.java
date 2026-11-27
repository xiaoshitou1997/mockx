package io.mockx.dto.workspace;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 工作区重命名请求。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RenameWorkspaceRequest {

    @NotBlank
    @Size(max = 128)
    private String name;
}
