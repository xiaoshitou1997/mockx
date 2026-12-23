package io.mockx.service.request.audit;

import io.mockx.common.web.PageReq;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.Instant;


@Schema(description = "管理端审计日志分页查询条件（跨工作区，M2）")
@Data
@EqualsAndHashCode(callSuper = true)
public class PageAdminAuditLogsReq extends PageReq {

        @Schema(description = "按工作区 ID 过滤，为空表示跨全部工作区（含平台级事件）")
        private Long workspaceId;

        @Schema(description = "按操作人用户名模糊过滤，为空表示不限定操作人")
        private String actorUsername;

        @Schema(description = "按审计事件关键字模糊过滤（如 SERVER/CREATE/DELETE，匹配事件枚举名），为空表示不限定")
        private String eventKeyword;

        @Schema(description = "起始时间（含），ISO-8601 日期时间格式，为空表示不限起始")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
        private Instant from;

        @Schema(description = "结束时间（不含），ISO-8601 日期时间格式，为空表示不限结束")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
        private Instant to;

}
