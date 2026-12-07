package io.mockx.service.response.llm;

import lombok.AllArgsConstructor;
import lombok.Data;
import io.swagger.v3.oas.annotations.media.Schema;


@Data
@AllArgsConstructor
@Schema(description = "大模型能力配置响应")
public class GetLlmCapabilitiesResponse {
    @Schema(description = "当前配置的模型标识（spring.ai.openai.chat.options.model）")
    private String modelId;
    @Schema(description = "模型上下文窗口长度，单位 token")
    private int context;
}
