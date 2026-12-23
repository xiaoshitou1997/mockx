package io.mockx.service.response.audit;

import io.mockx.service.entity.enums.AuditEventEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.Instant;


@Schema(description = "操作审计日志行（V35：谁·何时·事件，载荷在详情）")
@Data
@AllArgsConstructor
public class PageAuditLogItem {

    @Schema(description = "审计日志 ID")
    private Long id;

    @Schema(description = "操作人用户 ID")
    private Long actorId;

    @Schema(description = "操作人名称")
    private String actorName;

    @Schema(description = "审计事件（方案 E 事件目录）")
    private AuditEventEnum event;

    @Schema(description = "操作发生时间")
    private Instant createdAt;
}
