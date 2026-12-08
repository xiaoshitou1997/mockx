package io.mockx.service.service;

import io.mockx.service.response.health.GetHealthResp;
import org.springframework.boot.availability.ApplicationAvailability;
import org.springframework.boot.availability.LivenessState;
import org.springframework.stereotype.Service;

@Service
public class HealthService {

    private final ApplicationAvailability availability;

    public HealthService(ApplicationAvailability availability) {
        this.availability = availability;
    }

    public GetHealthResp getHealth() {
        LivenessState state = availability.getLivenessState();
        return new GetHealthResp(state == LivenessState.CORRECT ? "UP" : "DOWN");
    }
}
