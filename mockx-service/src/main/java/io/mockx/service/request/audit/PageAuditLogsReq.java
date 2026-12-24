package io.mockx.service.request.audit;

import io.mockx.common.web.PageReq;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.Instant;


@Schema(description = "审计日志分页查询条件")
@Data
@EqualsAndHashCode(callSuper = true)
public class PageAuditLogsReq extends PageReq {

        @Schema(description = "事件关键字模糊过滤（资源前缀如 SERVER 命中全族，或精确事件名 SERVER_CREATE），为空表示不限定")
        private String eventKeyword;

        @Schema(description = "关键字，模糊匹配操作人名")
        private String keyword;

        @Schema(description = "起始时间（含），ISO-8601，为空表示不限起始")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
        private Instant from;

        @Schema(description = "结束时间（不含），ISO-8601，为空表示不限结束")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
        private Instant to;

}
