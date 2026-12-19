package io.mockx.service.response.admin;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;


@Schema(description = "管理端工作区监管条目")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class AdminWorkspaceItem {

    @Schema(description = "工作区 ID")
    private Long id;

    @Schema(description = "工作区名")
    private String name;

    @Schema(description = "归属用户名")
    private String ownerUsername;

    @Schema(description = "归属显示名")
    private String ownerName;

    @Schema(description = "创建时间")
    private Instant createdAt;

    @Schema(description = "成员数（含 OWNER）")
    private long memberCount;

    @Schema(description = "服务数（含任意状态）")
    private long serverCount;
}
