package io.mockx.controller;

import io.mockx.common.web.ApiResponse;
import io.mockx.enums.Permission;
import io.mockx.security.RequirePermission;
import io.mockx.service.ScriptEngineService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/scripts")
public class ScriptController {

    private final ScriptEngineService scriptEngineService;

    public ScriptController(ScriptEngineService scriptEngineService) {
        this.scriptEngineService = scriptEngineService;
    }

    @GetMapping("/languages")
    @RequirePermission(Permission.SCRIPT_VIEW)
    public ApiResponse<List<String>> languages() {
        return ApiResponse.ok(scriptEngineService.supportedLanguages());
    }
}
