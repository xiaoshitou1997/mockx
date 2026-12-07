package io.mockx.service.controller;

import io.mockx.common.web.Result;
import io.mockx.service.config.LlmProperties;
import io.mockx.service.response.llm.GetLlmCapabilitiesResponse;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;


@RestController
@RequestMapping("/api/llm")
public class LlmController {
    private final LlmProperties properties;

    public LlmController(LlmProperties properties) {
        this.properties = properties;
    }

    @Operation(summary = "查询大模型能力配置")
    @GetMapping("/capabilities")
    @PreAuthorize("hasAuthority('platform:llm')")
    public Result<GetLlmCapabilitiesResponse> capabilities() {
        GetLlmCapabilitiesResponse view = new GetLlmCapabilitiesResponse(
                properties.getModel().getId(),
                properties.getModel().getInput(),
                properties.getModel().getContext(),
                properties.supportsVision());
        return Result.success(view);
    }
}
