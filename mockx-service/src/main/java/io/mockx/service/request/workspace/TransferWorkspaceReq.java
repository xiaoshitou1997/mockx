package io.mockx.service.request.workspace;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;


@Schema(description = "转让工作区所有权请求")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TransferWorkspaceReq {

    @Schema(description = "接收所有权的用户登录用户名，必填，最长 64 字符；原所有者转让后降为 EDITOR")
    @NotBlank(message = "{validation.workspace.username.notBlank}")
    @Size(max = 64, message = "{validation.workspace.username.size}")
    private String username;
}
