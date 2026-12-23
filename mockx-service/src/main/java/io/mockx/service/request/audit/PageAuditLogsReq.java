package io.mockx.service.request.audit;

import io.mockx.common.web.PageReq;
import io.mockx.service.entity.enums.AuditEventEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;


@Schema(description = "审计日志分页查询条件")
@Data
@EqualsAndHashCode(callSuper = true)
public class PageAuditLogsReq extends PageReq {

        @Schema(description = "按审计事件过滤（方案 E 事件目录，如 SERVER_CREATE），为空表示不限定")
        private AuditEventEnum event;

        @Schema(description = "关键字，模糊匹配操作人与资源名称")
        private String keyword;

}
