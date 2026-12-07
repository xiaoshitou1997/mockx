package io.mockx.service.controller;

import io.mockx.common.web.Result;
import io.mockx.service.response.diameter.GetDiameterDictionaryResponse;
import io.mockx.service.service.DiameterService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;


@RestController
@RequestMapping("/api/diameter")
public class DiameterController {

    private final DiameterService diameterService;

    public DiameterController(DiameterService diameterService) {
        this.diameterService = diameterService;
    }

    @Operation(summary = "查询 Diameter AVP 字典全部定义")
    @GetMapping("/dictionary")
    @PreAuthorize("hasAuthority('platform:diameter_dict')")
    public Result<GetDiameterDictionaryResponse> dictionary() {
        return Result.success(new GetDiameterDictionaryResponse(diameterService.dictionary()));
    }
}