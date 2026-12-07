package io.mockx.service.request.user;

import io.mockx.common.web.PageQuery;
import io.mockx.service.enums.UserStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;


@Schema(description = "用户列表分页查询条件载体")
@Data
public class ListUsersRequest implements PageQuery {

    @Schema(description = "页码，从 1 开始，默认 1")
    @Min(value = 1, message = "{validation.page.page.min}")
    private Integer page;

    @Schema(description = "每页条数，默认 20，范围 1-100")
    @Min(value = 1, message = "{validation.page.size.min}")
    @Max(value = PageQuery.MAX_SIZE, message = "{validation.page.size.max}")
    private Integer size;

    @Schema(description = "排序字段，默认 createdAt")
    private String sort;

    @Schema(description = "排序方向，取值 asc/desc，默认 desc")
    private String direction;

    @Schema(description = "按账号状态过滤，取值 ENABLED/DISABLED，选填")
    private UserStatusEnum status;

    @Schema(description = "关键字，匹配用户名或姓名，选填")
    private String keyword;

    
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
