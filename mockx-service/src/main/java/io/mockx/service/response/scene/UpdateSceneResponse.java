package io.mockx.service.response.scene;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import io.mockx.service.response.scene.ListSceneRow;


@Schema(description = "更新 Scene 响应载体")
@Data
@AllArgsConstructor
public class UpdateSceneResponse {
    @Schema(description = "更新后的 Scene 视图")
    private ListSceneRow scene;
}
