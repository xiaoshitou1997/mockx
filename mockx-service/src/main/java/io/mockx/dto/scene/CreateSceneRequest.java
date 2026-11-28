package io.mockx.dto.scene;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.Map;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class CreateSceneRequest {
    @NotBlank(message = "{validation.scene.name.notBlank}")
    private String name;
    private Map<String, Object> condition;
    private Integer priority = 0;
    @NotNull(message = "{validation.scene.responsePayload.notNull}")
    private Map<String, Object> responsePayload;
}
