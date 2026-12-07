package io.mockx.dto.llm;

import io.mockx.common.web.PageQuery;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

@Schema(description = "分页查询服务下对话列表请求载体")
@Data
public class ListServerConversationsRequest implements PageQuery {

    @Schema(description = "页码，从 1 开始，默认 1")
    @Min(value = 1, message = "{validation.page.page.min}")
    private long page = 1;

    @Schema(description = "每页条数，默认 20，范围 1-100")
    @Min(value = 1, message = "{validation.page.size.min}")
    @Max(value = 100, message = "{validation.page.size.max}")
    private long size = 20;

    @Schema(description = "排序字段，默认 createdAt")
    private String sort = "createdAt";

    @Schema(description = "排序方向，取值 asc/desc，默认 desc")
    private String direction = "desc";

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
