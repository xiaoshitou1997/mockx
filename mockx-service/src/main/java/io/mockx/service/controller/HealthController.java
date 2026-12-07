package io.mockx.service.controller;

import io.mockx.common.web.Result;
import io.mockx.service.response.health.GetHealthResponse;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.boot.availability.ApplicationAvailability;
import org.springframework.boot.availability.LivenessState;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;


@RestController
@RequestMapping("/api/health")
public class HealthController {

    private final ApplicationAvailability availability;

    public HealthController(ApplicationAvailability availability) {
        this.availability = availability;
    }

    @Operation(summary = "查询应用存活状态")
    @GetMapping
    public Result<GetHealthResponse> health() {
        LivenessState state = availability.getLivenessState();
        return Result.success(new GetHealthResponse(state == LivenessState.CORRECT ? "UP" : "DOWN"));
    }
}
