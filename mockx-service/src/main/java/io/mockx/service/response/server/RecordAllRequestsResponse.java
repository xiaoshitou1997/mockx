package io.mockx.service.response.server;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;


@Schema(description = "批量录制请求为场景的结果")
@Data
@AllArgsConstructor
public class RecordAllRequestsResponse {
    @Schema(description = "本次新建的场景数量")
    private int created;
}
