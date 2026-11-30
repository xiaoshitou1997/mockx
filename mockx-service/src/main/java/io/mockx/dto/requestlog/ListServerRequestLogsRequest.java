package io.mockx.dto.requestlog;

import io.mockx.common.web.PageQuery;
import io.mockx.protocol.log.RequestLogStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

@Schema(description = "单服务器维度请求日志分页查询条件")
@Data
public class ListServerRequestLogsRequest implements PageQuery {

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

    @Schema(description = "按请求状态过滤，取值 MATCHED/ENDPOINT_MISS/SCENE_MISS/ERROR，为空表示不限定状态")
    private RequestLogStatus status;

    @Schema(description = "按端点 ID 过滤，为空表示不限定端点")
    private Long endpointId;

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
