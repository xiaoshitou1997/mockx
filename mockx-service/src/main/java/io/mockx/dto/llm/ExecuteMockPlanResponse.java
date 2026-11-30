package io.mockx.dto.llm;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

@Schema(description = "执行 Mock 方案响应载体")
@Data
@AllArgsConstructor
public class ExecuteMockPlanResponse {
    @Schema(description = "方案落地结果消息")
    private ListMessageRow message;
}
