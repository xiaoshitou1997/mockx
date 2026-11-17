package io.mockx.dto.llm;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class MockPlan {
    private String summary;
    private List<MockPlanEndpoint> endpoints;
}
