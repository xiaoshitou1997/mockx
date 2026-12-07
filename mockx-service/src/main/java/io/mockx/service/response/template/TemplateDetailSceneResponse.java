package io.mockx.service.response.template;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.Map;


@Schema(description = "模板详情中的单个场景定义")
@Data
@AllArgsConstructor
public class TemplateDetailSceneResponse {
    @Schema(description = "模板场景主键 ID")
    private Long id;
    @Schema(description = "场景名称")
    private String name;
    @Schema(description = "展示顺序，数值小的排在前面")
    private Integer sortOrder;
    @Schema(description = "匹配优先级，数值越大越先参与匹配")
    private Integer priority;
    @Schema(description = "请求匹配条件 JSON：按请求载荷字段路径写期望值，支持 equalTo/matches/contains/"
            + "greaterThan/lessThan/before/after/absent/jsonPath 等操作符，空条件作为默认场景")
    private Map<String, Object> condition;
    @Schema(description = "命中后返回的响应报文 JSON：HTTP 为 status/headers/body，其它协议按报文顶层字段组织")
    private Map<String, Object> responsePayload;
}
