package io.mockx.service.response.dashboard;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;


@Schema(description = "存在失败请求的问题服务器统计项")
@Data
@AllArgsConstructor
public class ProblemServerResponse {

    @Schema(description = "服务器 ID")
    private Long serverId;

    @Schema(description = "服务器名称")
    private String serverName;

    @Schema(description = "统计时间窗内该服务器的失败请求数（状态非 MATCHED）")
    private long failedRequests;

    @Schema(description = "统计时间窗内该服务器的请求总数")
    private long requests;
}
