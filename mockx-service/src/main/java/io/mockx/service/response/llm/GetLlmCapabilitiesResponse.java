package io.mockx.service.response.llm;

import lombok.AllArgsConstructor;
import lombok.Data;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;


@Data
@AllArgsConstructor
@Schema(description = "大模型能力配置响应")
public class GetLlmCapabilitiesResponse {
    @Schema(description = "当前配置的模型标识，如 agnes-3.0-flash")
    private String modelId;
    @Schema(description = "模型支持的输入模态列表，取值 text/image")
    private List<String> input;
    @Schema(description = "模型上下文窗口长度，单位 token")
    private int context;
    @Schema(description = "是否支持图像输入（vision），即输入模态包含 image")
    private boolean visionSupported;
}
