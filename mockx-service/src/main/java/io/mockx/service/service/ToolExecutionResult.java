package io.mockx.service.integration.llm;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;


@Data
@NoArgsConstructor
@AllArgsConstructor
public class ToolExecutionResult {
    private boolean success;
    private Object data;
    private String error;

    public static ToolExecutionResult ok(Object data) {
        return new ToolExecutionResult(true, data, null);
    }

    public static ToolExecutionResult fail(String error) {
        return new ToolExecutionResult(false, null, error);
    }
}
