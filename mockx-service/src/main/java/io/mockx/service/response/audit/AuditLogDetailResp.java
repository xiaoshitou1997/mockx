package io.mockx.service.response.audit;

import io.mockx.service.entity.enums.AuditEventEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.Instant;


@Schema(description = "操作审计日志详情（含输入/输出载荷，V35）")
@Data
@AllArgsConstructor
public class AuditLogDetailResp {

    @Schema(description = "审计日志 ID")
    private Long id;

    @Schema(description = "操作人用户 ID")
    private Long actorId;

    @Schema(description = "操作人名称")
    private String actorName;

    @Schema(description = "审计事件（方案 E 事件目录）")
    private AuditEventEnum event;

    @Schema(description = "动作分类：BUSINESS=业务操作；GOVERNANCE=治理操作")
    private String category;

    @Schema(description = "资源族（与 /api/dicts/audit_resource 的 value 同源）")
    private String resource;

    @Schema(description = "操作发生时间")
    private Instant createdAt;

    @Schema(description = "请求载荷快照（脱敏+封顶后；历史行为空）")
    private String requestPayload;

    @Schema(description = "响应载荷快照（业务 data，脱敏后；历史行为空）")
    private String responsePayload;
}
