package io.mockx.dto.llm;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

@Schema(description = "继续 Agent 运行响应载体")
@Data
@AllArgsConstructor
public class ContinueChatResponse {
    @Schema(description = "继续运行生成的助手消息")
    private ListMessageRow message;
}
