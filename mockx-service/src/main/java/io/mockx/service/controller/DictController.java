package io.mockx.service.controller;

import io.mockx.common.web.Result;
import io.mockx.common.i18n.GetDictResponse;
import io.mockx.service.service.DictService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;



@RestController
@RequestMapping("/api/dicts")
public class DictController {

    private final DictService dictService;

    public DictController(DictService dictService) {
        this.dictService = dictService;
    }

    @Operation(summary = "按枚举域名查询字典选项")
    @GetMapping("/{enumName}")
    public Result<GetDictResponse> render(@PathVariable String enumName) {
        return Result.success(dictService.render(enumName));
    }
}
