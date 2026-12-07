package io.mockx.service.response.requestlog;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;


@Schema(description = "请求日志配置响应，暴露保留策略与分页上限")
@Data
@AllArgsConstructor
public class GetRequestLogSettingsResponse {

    @Schema(description = "请求日志保留时长（小时），超期记录会被清理")
    private int retentionHours;

    @Schema(description = "分页查询允许的最大每页条数")
    private int maximumPageSize;
}
