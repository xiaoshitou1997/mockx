package io.mockx.dto.workspace;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 工作区所有权转让请求。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TransferWorkspaceRequest {

    @NotBlank(message = "{validation.workspace.username.notBlank}")
    private String username;
}
