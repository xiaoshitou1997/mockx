package io.mockx.service.response.llm;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

import io.mockx.service.response.llm.MockPlanEndpoint;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Mock 方案内容，描述待创建的接口与场景集合")
public class MockPlan {
    @Schema(description = "方案整体说明，面向用户的中文摘要")
    private String summary;
    @Schema(description = "方案包含的接口定义列表")
    private List<MockPlanEndpoint> endpoints;
}
