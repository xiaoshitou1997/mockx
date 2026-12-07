package io.mockx.service.request.requestlog;

import io.mockx.common.web.PageQuery;
import io.mockx.service.enums.ProtocolEnum;
import io.mockx.service.protocol.log.RequestLogStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

import org.springframework.format.annotation.DateTimeFormat;

import java.time.Instant;


@Schema(description = "请求日志分页查询条件")
@Data
public class ListRequestLogsRequest implements PageQuery {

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

    @Schema(description = "按服务器 ID 过滤，为空表示不限定服务器")
    private Long serverId;

    @Schema(description = "按端点 ID 过滤，为空表示不限定端点")
    private Long endpointId;

    @Schema(description = "按协议过滤，取值 HTTP/SNMP/DIAMETER/COAP/WEBSOCKET/SMPP/LDAP/RADIUS，为空表示不限定协议")
    private ProtocolEnum protocol;

    @Schema(description = "按请求状态过滤，取值 MATCHED/ENDPOINT_MISS/SCENE_MISS/ERROR，为空表示不限定状态")
    private RequestLogStatusEnum status;

    @Schema(description = "按链路追踪 ID 精确过滤")
    private String traceId;

    @Schema(description = "关键字，模糊匹配服务器/端点/场景名称等内容")
    private String keyword;

    @Schema(description = "起始时间（含），ISO-8601 日期时间格式，为空表示不限起始")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private Instant from;

    @Schema(description = "结束时间（含），ISO-8601 日期时间格式，为空表示不限结束")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private Instant to;

    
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
