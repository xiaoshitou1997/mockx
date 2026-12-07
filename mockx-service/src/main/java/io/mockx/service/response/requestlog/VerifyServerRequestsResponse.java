package io.mockx.service.response.requestlog;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;


@Schema(description = "请求日志核验结果")
@Data
@AllArgsConstructor
public class VerifyServerRequestsResponse {

    @Schema(description = "实际匹配到的请求条数")
    private long matchedCount;

    @Schema(description = "核验时使用的最少匹配条数下限，未指定时为空")
    private Long minCount;

    @Schema(description = "核验时使用的最多匹配条数上限，未指定时为空")
    private Long maxCount;

    @Schema(description = "核验时使用的精确匹配条数，未指定时为空")
    private Long exactly;

    @Schema(description = "匹配条数是否满足全部核验条件")
    private boolean matches;
}
