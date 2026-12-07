package io.mockx.service.response.requestlog;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;


@Schema(description = "由请求日志录制生成的桩信息")
@Data
@AllArgsConstructor
public class RecordRequestResponse {

    @Schema(description = "录制生成的端点 ID")
    private Long endpointId;

    @Schema(description = "录制生成的场景 ID")
    private Long sceneId;
}
