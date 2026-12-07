package io.mockx.service.response.llm;

import lombok.AllArgsConstructor;
import lombok.Data;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

import io.mockx.service.response.llm.MockPlan;
import io.mockx.service.response.llm.MockPlanValidation;

@Data
@AllArgsConstructor
@Schema(description = "Mock 方案的响应，含方案内容与校验结果")
public class GetMockPlanResponse {

    public static final String STATUS_DRAFT = "DRAFT";
    public static final String STATUS_BUILDING = "BUILDING";
    public static final String STATUS_APPLIED = "APPLIED";
    public static final String STATUS_FAILED = "FAILED";

    @Schema(description = "Mock 方案主键")
    private Long id;
    @Schema(description = "方案状态，可选值 DRAFT（草稿）/BUILDING（落地中）/APPLIED（已生效）/FAILED（失败）")
    private String status;
    @Schema(description = "方案内容，模型尚未产出时为空")
    private MockPlan plan;
    @Schema(description = "方案校验结果，未执行校验时为空")
    private MockPlanValidation validation;
    @Schema(description = "方案创建时间")
    private Instant createdAt;
    @Schema(description = "方案最近更新时间")
    private Instant updatedAt;
}
