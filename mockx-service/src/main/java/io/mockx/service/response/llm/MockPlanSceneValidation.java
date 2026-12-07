package io.mockx.service.response.llm;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;
import lombok.Data;
import io.swagger.v3.oas.annotations.media.Schema;


@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Mock 方案中单个场景的校验结果")
public class MockPlanSceneValidation {
    @Schema(description = "被校验接口的路径标识")
    private String endpoint;
    @Schema(description = "被校验的场景名称")
    private String scene;
    @Schema(description = "该场景的校验状态，可选值 PASSED/FAILED/NOT_RUN")
    private String status;
    @Schema(description = "场景定义的期望 HTTP 状态码")
    private Integer expectedStatus;
    @Schema(description = "实际返回的 HTTP 状态码，未发起请求时为空")
    private Integer actualStatus;
    @Schema(description = "响应体字段是否与期望断言一致，未判定时为空")
    private Boolean bodyMatches;
}
