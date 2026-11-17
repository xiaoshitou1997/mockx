package io.mockx.dto.llm;

import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;
import lombok.Data;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class MockPlanSceneValidation {
    private String endpoint;
    private String scene;
    private String status;
    private Integer expectedStatus;
    private Integer actualStatus;
    private Boolean bodyMatches;
}
