package io.mockx.service.request.admin;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;


/**
 * 管理端工作区归属转移载体（M2）：语义对齐 V22 迁移的 SQL 版（workspaces.user_id 重指），
 * 与用户面 TransferWorkspaceReq（username+降权成员）不同：管理面按 userId 直改归属。
 */
@Schema(description = "管理端工作区归属转移请求载体")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class AdminTransferWorkspaceReq {

    @Schema(description = "目标业务用户 ID，必填；目标须存在且 ENABLED")
    @NotNull(message = "目标用户不能为空")
    private Long targetUserId;
}
