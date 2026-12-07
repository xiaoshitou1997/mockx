package io.mockx.service.response.llm;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import io.swagger.v3.oas.annotations.media.Schema;


@Data
@AllArgsConstructor
@NoArgsConstructor
@Schema(description = "Agent 运行中单次工具调用的执行结果")
public class ToolResultResponse {
    @Schema(description = "对应的工具调用标识")
    private String toolCallId;
    @Schema(description = "被调用的工具名称")
    private String name;
    @Schema(description = "工具执行结果，JSON 字符串")
    private String result;
}
