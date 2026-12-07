package io.mockx.service.request.server;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;


@Schema(description = "批量录制请求为场景请求载体")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RecordAllRequestsRequest {
    @Schema(description = "本次最多录制的场景数，默认 50，范围 1-200")
    @Min(value = 1, message = "{validation.server.recordAll.maxScenes.min}")
    @Max(value = 200, message = "{validation.server.recordAll.maxScenes.max}")
    private int maxScenes = 50;
}
