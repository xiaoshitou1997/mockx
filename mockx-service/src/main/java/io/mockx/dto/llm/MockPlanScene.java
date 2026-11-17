package io.mockx.dto.llm;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class MockPlanScene {
    private String name;
    private String purpose;
    private Map<String, Object> condition;
    private Map<String, Object> response;
    private Integer priority;
    private Map<String, Object> requestExample;
    private Integer expectedStatus;
    private Map<String, Object> expectedBodyFields;
}
