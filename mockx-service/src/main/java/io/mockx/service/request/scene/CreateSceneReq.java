package io.mockx.service.request.scene;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Map;


@Schema(description = "在 Endpoint 下创建 Scene 的请求体")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class CreateSceneReq {
    @Schema(description = "场景名称，同一 Endpoint 下不可重复，最长 128 字符", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "{validation.scene.name.notBlank}")
    @Size(max = 128, message = "{validation.scene.name.size}")
    private String name;
    @Schema(description = "请求匹配条件 JSON：按请求载荷字段路径写期望值，支持 equalTo/matches/contains/"
            + "greaterThan/lessThan/before/after/absent/jsonPath 等操作符，空条件作为默认场景；"
            + "同一 Endpoint 下条件不得重复")
    private Map<String, Object> condition;
    @Schema(description = "匹配优先级，数值越大越先参与匹配，默认 0")
    private Integer priority = 0;
    @Schema(description = "命中后返回的响应报文 JSON：HTTP 为 status/headers/body，其它协议按报文顶层字段组织",
            requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "{validation.scene.responsePayload.notNull}")
    private Map<String, Object> responsePayload;
}
