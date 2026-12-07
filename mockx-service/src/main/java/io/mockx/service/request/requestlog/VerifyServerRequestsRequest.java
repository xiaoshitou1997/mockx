package io.mockx.service.request.requestlog;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import jakarta.validation.constraints.Min;
import java.util.Map;


@Schema(description = "请求日志核验条件，按条件统计请求数并判断是否落在期望区间")
@Data
public class VerifyServerRequestsRequest {

    @Schema(description = "匹配条件，按字段名与期望值过滤请求日志，协议相关的动态结构，无固定字段")
    private Map<String, Object> condition;

    @Schema(description = "期望的最少匹配条数，取值不小于 0，为空表示不校验下限")
    @Min(value = 0, message = "{validation.verify.minCount.min}")
    private Long minCount;

    @Schema(description = "期望的最多匹配条数，取值不小于 0，为空表示不校验上限")
    @Min(value = 0, message = "{validation.verify.maxCount.min}")
    private Long maxCount;

    @Schema(description = "期望的精确匹配条数，取值不小于 0，为空表示不校验精确值")
    @Min(value = 0, message = "{validation.verify.exactly.min}")
    private Long exactly;

    @Schema(description = "统计时间窗（分钟），取值不小于 0，为空表示不限定时间范围")
    @Min(value = 0, message = "{validation.verify.sinceMinutes.min}")
    private Integer sinceMinutes;
}
