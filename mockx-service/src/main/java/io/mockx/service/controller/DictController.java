package io.mockx.service.controller;

import io.mockx.common.web.Result;
import io.mockx.common.i18n.GetDictResp;
import io.mockx.service.service.DictService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;



@RestController
@RequestMapping("/api/dicts")
public class DictController {

    private final DictService dictService;

    public DictController(DictService dictService) {
        this.dictService = dictService;
    }

    @Operation(summary = "按枚举域名查询字典选项（audit_resource 支持 scope=user=用户面可见资源族）")
    @GetMapping("/{enumName}")
    public Result<GetDictResp> render(@PathVariable String enumName,
                                      @RequestParam(required = false) String scope) {
        return Result.success(dictService.render(enumName, scope));
    }
}
