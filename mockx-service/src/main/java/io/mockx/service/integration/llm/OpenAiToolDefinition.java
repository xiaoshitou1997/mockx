package io.mockx.service.integration.llm;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

import io.mockx.service.integration.llm.OpenAiToolFunction;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class OpenAiToolDefinition {
    private String type;
    private OpenAiToolFunction function;

    public static OpenAiToolDefinition function(String name, String description, Map<String, Object> parameters) {
        return new OpenAiToolDefinition("function", new OpenAiToolFunction(name, description, parameters));
    }
}
