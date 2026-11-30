package io.mockx.dto.template;

import io.mockx.common.web.PageQuery;
import io.mockx.enums.Protocol;
import io.mockx.enums.TemplateScope;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

@Schema(description = "模板列表分页查询条件")
@Data
public class ListTemplatesRequest implements PageQuery {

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

    @Schema(description = "关键字，模糊匹配模板名称与说明")
    private String keyword;

    @Schema(description = "按协议筛选，取值为 Protocol 枚举名")
    private Protocol protocol;

    @Schema(description = "按分类精确筛选")
    private String category;

    @Schema(description = "按可见范围筛选：SYSTEM/WORKSPACE/USER")
    private TemplateScope scope;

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
