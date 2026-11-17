package io.mockx.dto.llm;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@AllArgsConstructor
public class MockPlanView {
    /** 展示状态（V2.7 起由关联 BUILD run 派生，非实体字段）：待执行 / 执行中 / 已落地 / 失败 */
    public static final String STATUS_DRAFT = "DRAFT";
    public static final String STATUS_BUILDING = "BUILDING";
    public static final String STATUS_APPLIED = "APPLIED";
    public static final String STATUS_FAILED = "FAILED";

    private Long id;
    private String status;
    private MockPlan plan;
    private MockPlanValidation validation;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
