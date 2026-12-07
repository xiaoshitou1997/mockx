package io.mockx.service.response.requestlog;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import io.mockx.service.response.requestlog.ListRequestLogRow;

@Schema(description = "查询请求日志详情响应载体")
@Data
@AllArgsConstructor
public class GetRequestLogResponse {
    @Schema(description = "目标请求日志视图")
    private ListRequestLogRow requestLog;
}
