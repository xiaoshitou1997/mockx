package io.mockx.service.controller;

import io.mockx.common.web.Result;
import io.mockx.service.response.script.GetScriptLanguagesResp;
import io.mockx.service.service.ScriptEngineService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;


@RestController
@RequestMapping("/api/scripts")
public class ScriptController {

    private final ScriptEngineService scriptEngineService;

    public ScriptController(ScriptEngineService scriptEngineService) {
        this.scriptEngineService = scriptEngineService;
    }

    @Operation(summary = "查询脚本引擎支持的脚本语言")
    @GetMapping("/languages")
    public Result<GetScriptLanguagesResp> getSupportedLanguages() {
        return Result.success(scriptEngineService.getSupportedLanguages());
    }
}
