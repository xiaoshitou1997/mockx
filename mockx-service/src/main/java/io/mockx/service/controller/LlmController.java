package io.mockx.service.controller;

import io.mockx.common.web.Result;
import io.mockx.service.response.llm.GetLlmCapabilitiesResponse;
import io.mockx.service.service.LlmService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;


@RestController
@RequestMapping("/api/llm")
public class LlmController {
    private final LlmService llmService;

    public LlmController(LlmService llmService) {
        this.llmService = llmService;
    }

    @Operation(summary = "查询大模型能力配置")
    @GetMapping("/capabilities")
    @PreAuthorize("hasAuthority('platform:llm')")
    public Result<GetLlmCapabilitiesResponse> getCapabilities() {
        return Result.success(llmService.getCapabilities());
    }
}
