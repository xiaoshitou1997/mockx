package io.mockx.service.response.audit;

import io.mockx.service.entity.enums.AuditActionEnum;
import io.mockx.service.entity.enums.AuditResourceTypeEnum;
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

    @Schema(description = "操作动作，取值 CREATE/UPDATE/START/STOP/RESTART/DELETE")
    private AuditActionEnum action;

    @Schema(description = "被操作资源类型，取值 SERVER/ENDPOINT/SCENE")
    private AuditResourceTypeEnum resourceType;

    @Schema(description = "被操作资源 ID")
    private Long resourceId;

    @Schema(description = "被操作资源名称")
    private String resourceName;

    @Schema(description = "操作发生时间")
    private Instant createdAt;
}
