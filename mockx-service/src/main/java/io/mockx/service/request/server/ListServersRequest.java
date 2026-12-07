package io.mockx.service.request.server;

import io.mockx.common.web.PageQuery;
import io.mockx.service.enums.ProtocolEnum;
import io.mockx.service.enums.ServerEnvironmentEnum;
import io.mockx.service.enums.ServerStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;


@Schema(description = "Server 列表分页查询条件")
@Data
public class ListServersRequest implements PageQuery {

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

    @Schema(description = "按协议筛选，取值为 ProtocolEnum 枚举名")
    private ProtocolEnum protocol;

    @Schema(description = "按运行状态筛选：STOPPED/STARTING/RUNNING/ERROR")
    private ServerStatusEnum status;

    @Schema(description = "按环境筛选：DEVELOPMENT/TEST/STAGING/PRODUCTION")
    private ServerEnvironmentEnum environment;

    @Schema(description = "按单个标签精确筛选")
    private String tag;

    @Schema(description = "关键字，模糊匹配名称、说明与主机地址")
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
