package io.mockx.service.request.audit;

import io.mockx.common.web.PageReq;
import io.mockx.service.entity.enums.AuditActionEnum;
import io.mockx.service.entity.enums.AuditResourceTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;


@Schema(description = "审计日志分页查询条件")
@Data
@EqualsAndHashCode(callSuper = true)
public class PageAuditLogsReq extends PageReq {

        @Schema(description = "按操作动作过滤，取值 CREATE/UPDATE/START/STOP/RESTART/DELETE，为空表示不限定动作")
        private AuditActionEnum action;

        @Schema(description = "按资源类型过滤，取值 SERVER/ENDPOINT/SCENE，为空表示不限定类型")
        private AuditResourceTypeEnum resourceType;

        @Schema(description = "关键字，模糊匹配操作人与资源名称")
        private String keyword;

}
