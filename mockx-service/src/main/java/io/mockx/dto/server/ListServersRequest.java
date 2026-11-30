package io.mockx.dto.server;

import io.mockx.common.web.PageQuery;
import io.mockx.enums.Protocol;
import io.mockx.enums.ServerEnvironment;
import io.mockx.enums.ServerStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

@Schema(description = "Server 列表分页查询条件")
@Data
public class ListServersRequest implements PageQuery {

    @Schema(description = "页码，从 1 开始，默认 1")
    @Min(value = 1, message = "{validation.page.page.min}")
    private long page = 1;

    @Schema(description = "每页条数，默认 20，上限 100")
    @Min(value = 1, message = "{validation.page.size.min}")
    @Max(value = 100, message = "{validation.page.size.max}")
    private long size = 20;

    @Schema(description = "排序字段，默认 createdAt")
    private String sort = "createdAt";

    @Schema(description = "排序方向：asc 或 desc，默认 desc")
    private String direction = "desc";

    @Schema(description = "按协议筛选，取值为 Protocol 枚举名")
    private Protocol protocol;

    @Schema(description = "按运行状态筛选：STOPPED/STARTING/RUNNING/ERROR")
    private ServerStatus status;

    @Schema(description = "按环境筛选：DEVELOPMENT/TEST/STAGING/PRODUCTION")
    private ServerEnvironment environment;

    @Schema(description = "按单个标签精确筛选")
    private String tag;

    @Schema(description = "关键字，模糊匹配名称、说明与主机地址")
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
