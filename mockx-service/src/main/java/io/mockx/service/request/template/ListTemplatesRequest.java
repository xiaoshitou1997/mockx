package io.mockx.service.request.template;

import io.mockx.common.web.PageQuery;
import io.mockx.service.enums.ProtocolEnum;
import io.mockx.service.enums.TemplateScopeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;


@Schema(description = "模板列表分页查询条件")
@Data
public class ListTemplatesRequest implements PageQuery {

    @Schema(description = "页码，从 1 开始，默认 1")
    @Min(value = 1, message = "{validation.page.page.min}")
    private Integer page;

    @Schema(description = "每页条数，默认 20，上限 100")
    @Min(value = 1, message = "{validation.page.size.min}")
    @Max(value = PageQuery.MAX_SIZE, message = "{validation.page.size.max}")
    private Integer size;

    @Schema(description = "排序字段，默认 createdAt")
    private String sort;

    @Schema(description = "排序方向：asc 或 desc，默认 desc")
    private String direction;

    @Schema(description = "关键字，模糊匹配模板名称与说明")
    private String keyword;

    @Schema(description = "按协议筛选，取值为 ProtocolEnum 枚举名")
    private ProtocolEnum protocol;

    @Schema(description = "按分类精确筛选")
    private String category;

    @Schema(description = "按可见范围筛选：SYSTEM/WORKSPACE/USER")
    private TemplateScopeEnum scope;

    
    public void setPage(Integer page) {

            this.page = page == null ? PageQuery.DEFAULT_PAGE : page;

        }

    

        public void setSize(Integer size) {

            this.size = size == null ? PageQuery.DEFAULT_SIZE : size;

        }

    

        @Override

        public String getSort() {

            if (sort == null || sort.isBlank()) {

                return null;

            }
        return sort == null || sort.isBlank() ? null : sort + "," + (direction == null || direction.isBlank() ? "asc" : direction);
    }
}
