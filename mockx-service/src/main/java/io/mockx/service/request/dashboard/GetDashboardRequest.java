package io.mockx.service.request.dashboard;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;


@Schema(description = "查询总览统计请求载体（管理端与工作区端点共用，形态相同）")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class GetDashboardRequest {
    @Schema(description = "统计时间窗（小时），默认 168，范围 1-8760")
    @Min(value = 1, message = "{validation.dashboard.rangeHours.min}")
    @Max(value = 8760, message = "{validation.dashboard.rangeHours.max}")
    private int rangeHours = 168;
}
