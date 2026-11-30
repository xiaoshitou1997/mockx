package io.mockx.dto.llm;

import io.mockx.common.web.PageQuery;
import io.mockx.enums.ConversationStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

@Data
@Schema(description = "分页查询当前用户对话的查询参数")
public class ListUserConversationsRequest implements PageQuery {

    @Min(value = 1, message = "{validation.page.page.min}")
    @Schema(description = "页码，从 1 开始，缺省 1")
    private long page = 1;

    @Min(value = 1, message = "{validation.page.size.min}")
    @Max(value = 100, message = "{validation.page.size.max}")
    @Schema(description = "每页条数，取值 1-100，缺省 20")
    private long size = 20;

    @Schema(description = "排序字段名，缺省按创建时间 createdAt")
    private String sort = "createdAt";

    @Schema(description = "排序方向，可选值 asc/desc，缺省 desc")
    private String direction = "desc";

    @Schema(description = "按对话标题模糊匹配的关键词，可为空")
    private String keyword;

    @Schema(description = "按对话状态过滤，可选值 ACTIVE/ARCHIVED，为空表示全部状态")
    private ConversationStatus status;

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
