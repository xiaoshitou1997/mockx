package io.mockx.service.request.requestlog;

import io.mockx.common.web.PageReq;
import io.mockx.service.entity.enums.ProtocolEnum;
import io.mockx.service.service.protocol.log.RequestLogStatusEnum;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.Instant;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;


@Schema(description = "请求日志分页查询条件")
@Data
@EqualsAndHashCode(callSuper = true)
public class PageRequestLogsReq extends PageReq {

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

}
