package io.mockx.service.response.llm;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import io.swagger.v3.oas.annotations.media.Schema;


@Data
@AllArgsConstructor
@NoArgsConstructor
@Schema(description = "Agent 运行中模型发起的单次工具调用")
public class ToolCallResponse {
    @Schema(description = "工具调用标识，与模型侧 tool_call_id 对应")
    private String id;
    @Schema(description = "被调用的工具名称，如 create_endpoint")
    private String name;
    @Schema(description = "工具调用入参，JSON 字符串")
    private String arguments;
}
