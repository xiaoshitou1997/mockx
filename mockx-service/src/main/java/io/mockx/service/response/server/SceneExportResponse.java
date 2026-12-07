package io.mockx.service.response.server;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;


@Schema(description = "导出配置中的单个 Scene 定义")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class SceneExportResponse {
    @Schema(description = "场景名称，同一 Endpoint 下不可重复")
    @NotBlank(message = "{validation.scene.name.notBlank}")
    @Size(max = 128, message = "{validation.scene.name.size}")
    private String name;
    @Schema(description = "匹配优先级，数值越大越先参与匹配，默认 0")
    private Integer priority;
    @Schema(description = "请求匹配条件 JSON：按请求载荷字段路径写期望值，支持 equalTo/matches/contains/"
            + "greaterThan/lessThan/before/after/absent/jsonPath 等操作符，空条件作为默认场景")
    private Map<String, Object> condition;
    @Schema(description = "命中后返回的响应报文 JSON：HTTP 为 status/headers/body，其它协议按报文顶层字段组织")
    @NotNull(message = "{validation.scene.responsePayload.notNull}")
    private Map<String, Object> responsePayload;
}
