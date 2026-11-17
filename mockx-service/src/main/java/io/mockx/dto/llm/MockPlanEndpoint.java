package io.mockx.dto.llm;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class MockPlanEndpoint {
    private String name;
    private String method;
    private String path;
    private Map<String, Object> requestSchema;
    private Map<String, Object> responseSchema;
    private List<MockPlanScene> scenes;
    private Map<String, Object> route;
}
