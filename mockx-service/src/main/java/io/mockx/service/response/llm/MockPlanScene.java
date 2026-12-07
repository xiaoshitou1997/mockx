package io.mockx.service.response.llm;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.Map;


@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Mock 方案中的单个场景定义")
public class MockPlanScene {
    @Schema(description = "场景名称")
    private String name;
    @Schema(description = "场景用途说明")
    private String purpose;
    @Schema(description = "场景命中条件，键值结构由模型给出")
    private Map<String, Object> condition;
    @Schema(description = "命中后返回的响应体内容")
    private Map<String, Object> response;
    @Schema(description = "场景优先级，数值越小越先匹配")
    private Integer priority;
    @Schema(description = "用于验证该场景的请求示例")
    private Map<String, Object> requestExample;
    @Schema(description = "期望的 HTTP 响应状态码，用于方案校验")
    private Integer expectedStatus;
    @Schema(description = "期望的响应体字段断言，用于方案校验")
    private Map<String, Object> expectedBodyFields;
}
