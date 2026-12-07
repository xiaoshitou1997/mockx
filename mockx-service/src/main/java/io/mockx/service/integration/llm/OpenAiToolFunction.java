package io.mockx.service.integration.llm;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;


@Data
@NoArgsConstructor
@AllArgsConstructor
public class OpenAiToolFunction {
    private String name;
    private String description;
    private Map<String, Object> parameters;
}
