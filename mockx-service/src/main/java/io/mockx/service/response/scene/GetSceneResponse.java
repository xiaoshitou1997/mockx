package io.mockx.service.response.scene;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import io.mockx.service.response.scene.ListSceneRow;

@Schema(description = "查询 Scene 详情响应载体")
@Data
@AllArgsConstructor
public class GetSceneResponse {
    @Schema(description = "目标 Scene 视图")
    private ListSceneRow scene;
}
