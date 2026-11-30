package io.mockx.dto.audit;

import io.mockx.common.web.PageQuery;
import io.mockx.enums.AuditAction;
import io.mockx.enums.AuditResourceType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

@Schema(description = "审计日志分页查询条件")
@Data
public class ListAuditLogsRequest implements PageQuery {

    @Schema(description = "页码，从 1 开始", defaultValue = "1")
    @Min(value = 1, message = "{validation.page.page.min}")
    private long page = 1;

    @Schema(description = "每页条数，取值 1-100", defaultValue = "20")
    @Min(value = 1, message = "{validation.page.size.min}")
    @Max(value = 100, message = "{validation.page.size.max}")
    private long size = 20;

    @Schema(description = "排序字段，默认按创建时间排序", defaultValue = "createdAt")
    private String sort = "createdAt";

    @Schema(description = "排序方向，取值 asc/desc", defaultValue = "desc")
    private String direction = "desc";

    @Schema(description = "按操作动作过滤，取值 CREATE/UPDATE/START/STOP/RESTART/DELETE，为空表示不限定动作")
    private AuditAction action;

    @Schema(description = "按资源类型过滤，取值 SERVER/ENDPOINT/SCENE，为空表示不限定类型")
    private AuditResourceType resourceType;

    @Schema(description = "关键字，模糊匹配操作人与资源名称")
    private String keyword;

    @Override
    public long page() {
        return page;
    }

    @Override
    public long size() {
        return size;
    }

    @Override
    public String sort() {
        return sort == null || sort.isBlank() ? null : sort + "," + (direction == null || direction.isBlank() ? "asc" : direction);
    }
}
