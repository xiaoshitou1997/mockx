package io.mockx.service.response.dashboard;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.Instant;


@Schema(description = "请求趋势的单个时间桶统计")
@Data
@AllArgsConstructor
public class RequestTrendResponse {

    @Schema(description = "时间桶起始时间，按小时或按天对齐取决于统计时间窗长度")
    private Instant bucketStart;

    @Schema(description = "该时间桶内的请求总数")
    private long requests;

    @Schema(description = "该时间桶内命中场景的请求数")
    private long matched;

    @Schema(description = "该时间桶内未命中或失败的请求数")
    private long failed;
}
