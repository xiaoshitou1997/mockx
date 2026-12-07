package io.mockx.service.controller;

import io.mockx.common.web.Result;
import io.mockx.service.config.LlmProperties;
import io.mockx.service.response.llm.GetLlmCapabilitiesResponse;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;


@RestController
@RequestMapping("/api/llm")
public class LlmController {
    private final OpenAiChatModel chatModel;
    private final LlmProperties properties;

    public LlmController(OpenAiChatModel chatModel, LlmProperties properties) {
        this.chatModel = chatModel;
        this.properties = properties;
    }

    @Operation(summary = "查询大模型能力配置")
    @GetMapping("/capabilities")
    @PreAuthorize("hasAuthority('platform:llm')")
    public Result<GetLlmCapabilitiesResponse> capabilities() {
        String modelId = chatModel.getDefaultOptions() == null
                ? null : chatModel.getDefaultOptions().getModel();
        return Result.success(new GetLlmCapabilitiesResponse(modelId, properties.getModel().getContext()));
    }
}
