package io.mockx.dto.llm;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;
import lombok.Data;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class MockPlanValidation {
    private String status;
    private List<MockPlanSceneValidation> scenes;
}
