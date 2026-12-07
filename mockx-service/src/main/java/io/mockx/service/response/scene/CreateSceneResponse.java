package io.mockx.service.response.scene;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import io.mockx.service.response.scene.ListSceneRow;

@Schema(description = "创建 Scene 响应载体")
@Data
@AllArgsConstructor
public class CreateSceneResponse {
    @Schema(description = "创建成功的 Scene 视图")
    private ListSceneRow scene;
}
