package io.mockx.service.response.scene;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.Instant;
import java.util.Map;

/**
 * 更新 Scene 响应载体
 * 单对象响应按规范平铺业务字段（不嵌套行对象）；行元素复制构造器供 Service 出口转换使用
 */
@Schema(description = "更新 Scene 响应载体")
@Data
@AllArgsConstructor
public class UpdateSceneResponse {
    @Schema(description = "Scene 主键 ID")
    private Long id;
    @Schema(description = "所属 Endpoint 的 ID")
    private Long endpointId;
    @Schema(description = "场景名称")
    private String name;
    @Schema(description = "匹配优先级，数值越大越先参与匹配")
    private Integer priority;
    @Schema(description = "请求匹配条件 JSON：按请求载荷字段路径写期望值，支持 equalTo/matches/contains/"
    + "greaterThan/lessThan/before/after/absent/jsonPath 等操作符，空条件作为默认场景")
    private Map<String, Object> condition;
    @Schema(description = "命中后返回的响应报文 JSON：HTTP 为 status/headers/body，其它协议按报文顶层字段组织")
    private Map<String, Object> responsePayload;
    @Schema(description = "创建时间")
    private Instant createdAt;

    public UpdateSceneResponse(ListSceneResponseItem scene) {
        this.id = scene.getId();
        this.endpointId = scene.getEndpointId();
        this.name = scene.getName();
        this.priority = scene.getPriority();
        this.condition = scene.getCondition();
        this.responsePayload = scene.getResponsePayload();
        this.createdAt = scene.getCreatedAt();
    }
}
