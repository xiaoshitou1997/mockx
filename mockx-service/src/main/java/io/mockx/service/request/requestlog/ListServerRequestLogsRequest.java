package io.mockx.service.request.requestlog;

import io.mockx.common.web.PageQuery;
import io.mockx.service.protocol.log.RequestLogStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;


@Schema(description = "单服务器维度请求日志分页查询条件")
@Data
public class ListServerRequestLogsRequest implements PageQuery {

    @Schema(description = "页码，从 1 开始", defaultValue = "1")
    @Min(value = 1, message = "{validation.page.page.min}")
    private Integer page;

    @Schema(description = "每页条数，取值 1-100", defaultValue = "20")
    @Min(value = 1, message = "{validation.page.size.min}")
    @Max(value = PageQuery.MAX_SIZE, message = "{validation.page.size.max}")
    private Integer size;

    @Schema(description = "排序字段，默认按创建时间排序", defaultValue = "createdAt")
    private String sort;

    @Schema(description = "排序方向，取值 asc/desc", defaultValue = "desc")
    private String direction;

    @Schema(description = "按请求状态过滤，取值 MATCHED/ENDPOINT_MISS/SCENE_MISS/ERROR，为空表示不限定状态")
    private RequestLogStatusEnum status;

    @Schema(description = "按端点 ID 过滤，为空表示不限定端点")
    private Long endpointId;

    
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
