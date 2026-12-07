package io.mockx.service.response.llm;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;
import lombok.Data;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import io.mockx.service.response.llm.MockPlanSceneValidation;


@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Mock 方案的整体校验结果")
public class MockPlanValidation {
    @Schema(description = "总体校验状态，可选值 PASSED/FAILED/NOT_RUN（未执行校验）")
    private String status;
    @Schema(description = "逐场景的校验明细列表")
    private List<MockPlanSceneValidation> scenes;
}
