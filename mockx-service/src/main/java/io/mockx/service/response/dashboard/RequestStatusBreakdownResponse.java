package io.mockx.service.response.dashboard;

import io.mockx.service.protocol.log.RequestLogStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;


@Schema(description = "按请求状态聚合的数量分布项")
@Data
@AllArgsConstructor
public class RequestStatusBreakdownResponse {

    @Schema(description = "请求状态，取值 MATCHED/ENDPOINT_MISS/SCENE_MISS/ERROR")
    private RequestLogStatusEnum status;

    @Schema(description = "该状态在统计时间窗内的请求数量")
    private long count;
}
