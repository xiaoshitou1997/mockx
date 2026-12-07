package io.mockx.controller;

import io.mockx.common.web.Result;
import io.mockx.dto.script.ListScriptLanguagesResponse;
import io.mockx.service.ScriptEngineService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;

@RestController
@RequestMapping("/api/scripts")
public class ScriptController {

    private final ScriptEngineService scriptEngineService;

    public ScriptController(ScriptEngineService scriptEngineService) {
        this.scriptEngineService = scriptEngineService;
    }

    @Operation(summary = "查询脚本引擎支持的脚本语言")
    @GetMapping("/languages")
    @PreAuthorize("hasAuthority('platform:script')")
    public Result<ListScriptLanguagesResponse> languages() {
        return Result.success(new ListScriptLanguagesResponse(scriptEngineService.supportedLanguages()));
    }
}
