package io.mockx.service.controller;

import io.mockx.common.web.Result;
import io.mockx.service.response.health.GetHealthResponse;
import io.mockx.service.service.HealthService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;


@RestController
@RequestMapping("/api/health")
public class HealthController {

    private final HealthService healthService;

    public HealthController(HealthService healthService) {
        this.healthService = healthService;
    }

    @Operation(summary = "查询应用存活状态")
    @GetMapping
    public Result<GetHealthResponse> getHealth() {
        return Result.success(healthService.getHealth());
    }
}
