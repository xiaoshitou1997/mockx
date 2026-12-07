package io.mockx.service.response.health;

import io.swagger.v3.oas.annotations.media.Schema;


@Schema(description = "应用健康状态响应载体")
public record GetHealthResponse(
        @Schema(description = "存活状态，取值 UP/DOWN") String status) {
}
