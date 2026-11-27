package io.mockx.controller;

import io.mockx.common.web.ApiResponse;
import io.mockx.enums.Permission;
import io.mockx.security.RequirePermission;
import io.mockx.config.LlmProperties;
import io.mockx.dto.llm.LlmCapabilitiesView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/llm")
public class LlmController {
    private final LlmProperties properties;

    public LlmController(LlmProperties properties) {
        this.properties = properties;
    }

    @GetMapping("/capabilities")
    @RequirePermission(Permission.LLM_VIEW)
    public ApiResponse<LlmCapabilitiesView> capabilities() {
        LlmCapabilitiesView view = new LlmCapabilitiesView(
                properties.getModel().getId(),
                properties.getModel().getInput(),
                properties.getModel().getContext(),
                properties.supportsVision());
        return ApiResponse.ok(view);
    }
}
