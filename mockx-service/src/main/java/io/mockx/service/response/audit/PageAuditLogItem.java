package io.mockx.service.response.audit;

import io.mockx.service.entity.enums.AuditEventEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.Instant;


@Schema(description = "操作审计日志行")
@Data
@AllArgsConstructor
public class PageAuditLogItem {

    @Schema(description = "审计日志 ID")
    private Long id;

    @Schema(description = "所属工作区 ID，平台级操作时为空")
    private Long workspaceId;

    @Schema(description = "操作人用户 ID")
    private Long actorId;

    @Schema(description = "操作人名称")
    private String actorName;

    @Schema(description = "审计事件（方案 E 事件目录，如 SERVER_CREATE——事件与写端点一一对应）")
    private AuditEventEnum event;

    @Schema(description = "被操作资源 ID")
    private Long resourceId;

    @Schema(description = "被操作资源名称")
    private String resourceName;

    @Schema(description = "操作发生时间")
    private Instant createdAt;

    @Schema(description = "所属工作区名称，平台级操作或工作区已删除时为空")
    private String workspaceName;
}
