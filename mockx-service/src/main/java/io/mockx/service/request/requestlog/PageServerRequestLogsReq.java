package io.mockx.service.request.requestlog;

import io.mockx.common.web.PageReq;
import io.mockx.service.service.protocol.log.RequestLogStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;


@Schema(description = "单服务器维度请求日志分页查询条件")
@Data
@EqualsAndHashCode(callSuper = true)
public class PageServerRequestLogsReq extends PageReq {

        @Schema(description = "按请求状态过滤，取值 MATCHED/ENDPOINT_MISS/SCENE_MISS/ERROR，为空表示不限定状态")
        private RequestLogStatusEnum status;

        @Schema(description = "按端点 ID 过滤，为空表示不限定端点")
        private Long endpointId;

}
